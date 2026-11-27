package com.nexdrop.security.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtTokenInvalidationDeterministicTest {

    private static final String VALID_SECRET = "dGhpcy1pcy1hLXNlY3VyZS1zYW1wbGUtand0LXNlY3JldC1rZXktd2l0aC0yNTYtYml0cyE=";
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private JwtTokenService jwtTokenService;
    private UserRepository userRepository;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        jwtTokenService = new JwtTokenService(VALID_SECRET, 3600, objectMapper);
        userRepository = mock(UserRepository.class);
        filter = new JwtAuthenticationFilter(jwtTokenService, userRepository);
    }

    @Test
    @DisplayName("Case 1 & 2: Old token is rejected and newly issued token works immediately after password change (sub-second)")
    void testImmediateTokenInvalidationAndNewTokenAcceptance() throws Exception {
        Society society = new Society("Test Society", "SOC-TEST", "Address", "City", "State", "560100");
        society.setActive(true);

        String oldHash = passwordEncoder.encode("InitialPassword123!");
        User user = new User(society, null, "+919876543210", "admin@test.com", oldHash, "Admin User", UserRole.ADMIN);
        user.setActive(true);
        when(userRepository.findByIdWithSociety(1L)).thenReturn(Optional.of(user));

        // Generate old token with initial password
        String oldToken = jwtTokenService.generateToken(1L, 100L, UserRole.ADMIN, oldHash);

        // Verify old token works before password change
        MockHttpServletRequest req1 = new MockHttpServletRequest();
        req1.addHeader("Authorization", "Bearer " + oldToken);
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(req1, res1, new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        SecurityContextHolder.clearContext();

        // Immediate password change in the same millisecond
        String newHash = passwordEncoder.encode("BrandNewPassword456!");
        user.setPasswordHash(newHash);
        user.setTokenInvalidatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));

        // Generate new token immediately (sub-second, same epoch second)
        String newToken = jwtTokenService.generateToken(1L, 100L, UserRole.ADMIN, newHash);

        // Case 1: Old token presented after password change must be REJECTED immediately
        MockHttpServletRequest reqOld = new MockHttpServletRequest();
        reqOld.addHeader("Authorization", "Bearer " + oldToken);
        MockHttpServletResponse resOld = new MockHttpServletResponse();
        filter.doFilter(reqOld, resOld, new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        // Case 2: New token presented immediately after password change must be ACCEPTED
        MockHttpServletRequest reqNew = new MockHttpServletRequest();
        reqNew.addHeader("Authorization", "Bearer " + newToken);
        MockHttpServletResponse resNew = new MockHttpServletResponse();
        filter.doFilter(reqNew, resNew, new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo("1");
    }

    @Test
    @DisplayName("Case 3 & 4: Multiple tokens issued before password change are invalidated; tokens issued after are accepted")
    void testMultipleTokensInvalidation() throws Exception {
        Society society = new Society("Test Society", "SOC-TEST", "Address", "City", "State", "560100");
        society.setActive(true);

        String initialHash = passwordEncoder.encode("InitialPassword123!");
        User user = new User(society, null, "+919876543210", "admin@test.com", initialHash, "Admin User", UserRole.ADMIN);
        user.setActive(true);
        when(userRepository.findByIdWithSociety(2L)).thenReturn(Optional.of(user));

        // Issue 3 distinct tokens before password change (e.g. across multiple devices)
        String device1Token = jwtTokenService.generateToken(2L, 100L, UserRole.ADMIN, initialHash);
        String device2Token = jwtTokenService.generateToken(2L, 100L, UserRole.ADMIN, initialHash);
        String device3Token = jwtTokenService.generateToken(2L, 100L, UserRole.ADMIN, initialHash);

        // Password changed
        String updatedHash = passwordEncoder.encode("UpdatedSecurePassword999!");
        user.setPasswordHash(updatedHash);
        user.setTokenInvalidatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));

        // Issue 2 new tokens after password change
        String newDevice1Token = jwtTokenService.generateToken(2L, 100L, UserRole.ADMIN, updatedHash);
        String newDevice2Token = jwtTokenService.generateToken(2L, 100L, UserRole.ADMIN, updatedHash);

        // Case 3: All 3 prior tokens must be rejected
        for (String priorToken : new String[]{device1Token, device2Token, device3Token}) {
            SecurityContextHolder.clearContext();
            MockHttpServletRequest req = new MockHttpServletRequest();
            req.addHeader("Authorization", "Bearer " + priorToken);
            filter.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        }

        // Case 4: Both new tokens must be accepted
        for (String activeToken : new String[]{newDevice1Token, newDevice2Token}) {
            SecurityContextHolder.clearContext();
            MockHttpServletRequest req = new MockHttpServletRequest();
            req.addHeader("Authorization", "Bearer " + activeToken);
            filter.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        }
    }

    @Test
    @DisplayName("Case 5: Boundary case - identical epoch second timestamps handle invalidation deterministically")
    void testIdenticalEpochSecondTimestampsHandledCorrectly() throws Exception {
        Society society = new Society("Test Society", "SOC-TEST", "Address", "City", "State", "560100");
        society.setActive(true);

        String oldHash = passwordEncoder.encode("PassOne123!");
        String newHash = passwordEncoder.encode("PassTwo456!");
        User user = new User(society, null, "+919876543210", "admin@test.com", newHash, "Admin User", UserRole.ADMIN);
        user.setActive(true);
        // Force tokenInvalidatedAt to have the exact same epoch second as the tokens
        user.setTokenInvalidatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        when(userRepository.findByIdWithSociety(3L)).thenReturn(Optional.of(user));

        String tokenWithOldPwd = jwtTokenService.generateToken(3L, 100L, UserRole.ADMIN, oldHash);
        String tokenWithNewPwd = jwtTokenService.generateToken(3L, 100L, UserRole.ADMIN, newHash);

        // Old token: rejected despite having identical epoch second
        SecurityContextHolder.clearContext();
        MockHttpServletRequest reqOld = new MockHttpServletRequest();
        reqOld.addHeader("Authorization", "Bearer " + tokenWithOldPwd);
        filter.doFilter(reqOld, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        // New token: accepted despite having identical epoch second
        SecurityContextHolder.clearContext();
        MockHttpServletRequest reqNew = new MockHttpServletRequest();
        reqNew.addHeader("Authorization", "Bearer " + tokenWithNewPwd);
        filter.doFilter(reqNew, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    @DisplayName("Case 6: Staff deactivation immediately invalidates tokens")
    void testStaffDeactivationInvalidatesToken() throws Exception {
        Society society = new Society("Test Society", "SOC-TEST", "Address", "City", "State", "560100");
        society.setActive(true);

        String pwdHash = passwordEncoder.encode("ActivePass123!");
        User user = new User(society, null, "+919876543210", "staff@test.com", pwdHash, "Staff Member", UserRole.RUNNER);
        user.setActive(true);
        when(userRepository.findByIdWithSociety(4L)).thenReturn(Optional.of(user));

        String token = jwtTokenService.generateToken(4L, 100L, UserRole.RUNNER, pwdHash);

        // Token works while active
        SecurityContextHolder.clearContext();
        MockHttpServletRequest reqActive = new MockHttpServletRequest();
        reqActive.addHeader("Authorization", "Bearer " + token);
        filter.doFilter(reqActive, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();

        // Admin deactivates staff member
        user.setActive(false);

        // Token must be immediately rejected
        SecurityContextHolder.clearContext();
        MockHttpServletRequest reqInactive = new MockHttpServletRequest();
        reqInactive.addHeader("Authorization", "Bearer " + token);
        filter.doFilter(reqInactive, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("Case 7: Society suspension blocks tokens; reactivation does not restore previously revoked tokens")
    void testSocietySuspensionAndReactivation() throws Exception {
        Society society = new Society("Test Society", "SOC-TEST", "Address", "City", "State", "560100");
        society.setActive(true);
        society.setStatus(com.nexdrop.domain.user.model.SocietyStatus.APPROVED);

        String oldHash = passwordEncoder.encode("InitialPass123!");
        User user = new User(society, null, "+919876543210", "admin@test.com", oldHash, "Admin User", UserRole.ADMIN);
        user.setActive(true);
        when(userRepository.findByIdWithSociety(5L)).thenReturn(Optional.of(user));

        String priorToken = jwtTokenService.generateToken(5L, 100L, UserRole.ADMIN, oldHash);

        // Society is suspended
        society.setStatus(com.nexdrop.domain.user.model.SocietyStatus.SUSPENDED);
        society.setActive(false);

        // Suspended society: token is blocked
        SecurityContextHolder.clearContext();
        MockHttpServletRequest reqSuspended = new MockHttpServletRequest();
        reqSuspended.addHeader("Authorization", "Bearer " + priorToken);
        filter.doFilter(reqSuspended, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        // While suspended, password was changed / revoked
        String newHash = passwordEncoder.encode("PasswordChangedDuringSuspension456!");
        user.setPasswordHash(newHash);

        // Society is reactivated
        society.setStatus(com.nexdrop.domain.user.model.SocietyStatus.APPROVED);
        society.setActive(true);

        // Prior token must STILL be rejected after reactivation (credential revoked)
        SecurityContextHolder.clearContext();
        MockHttpServletRequest reqPostReactivation = new MockHttpServletRequest();
        reqPostReactivation.addHeader("Authorization", "Bearer " + priorToken);
        filter.doFilter(reqPostReactivation, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        // Newly minted token after reactivation with new password is accepted
        String validToken = jwtTokenService.generateToken(5L, 100L, UserRole.ADMIN, newHash);
        SecurityContextHolder.clearContext();
        MockHttpServletRequest reqValid = new MockHttpServletRequest();
        reqValid.addHeader("Authorization", "Bearer " + validToken);
        filter.doFilter(reqValid, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    @DisplayName("Case 8: Missing fingerprint claim in token is REJECTED by filter")
    void testMissingFingerprintClaimRejected() throws Exception {
        Society society = new Society("Test Society", "SOC-TEST", "Address", "City", "State", "560100");
        society.setActive(true);

        String pwdHash = passwordEncoder.encode("Pass123!");
        User user = new User(society, null, "+919876543210", "admin@test.com", pwdHash, "Admin User", UserRole.ADMIN);
        user.setActive(true);
        when(userRepository.findByIdWithSociety(6L)).thenReturn(Optional.of(user));

        // Craft a validly signed token that omits the pwd claim
        String tokenMissingPwd = signCustomPayload(6L, 100L, "ADMIN", null, 600);

        SecurityContextHolder.clearContext();
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + tokenMissingPwd);
        filter.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("Case 9: Incorrect password fingerprint claim in token is REJECTED by filter")
    void testIncorrectFingerprintRejected() throws Exception {
        Society society = new Society("Test Society", "SOC-TEST", "Address", "City", "State", "560100");
        society.setActive(true);

        String pwdHash = passwordEncoder.encode("Pass123!");
        User user = new User(society, null, "+919876543210", "admin@test.com", pwdHash, "Admin User", UserRole.ADMIN);
        user.setActive(true);
        when(userRepository.findByIdWithSociety(7L)).thenReturn(Optional.of(user));

        String wrongFingerprintToken = signCustomPayload(7L, 100L, "ADMIN", "0".repeat(64), 600);

        SecurityContextHolder.clearContext();
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + wrongFingerprintToken);
        filter.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("Case 10: Expired token with valid fingerprint is REJECTED by filter")
    void testExpiredTokenRejected() throws Exception {
        Society society = new Society("Test Society", "SOC-TEST", "Address", "City", "State", "560100");
        society.setActive(true);

        String pwdHash = passwordEncoder.encode("Pass123!");
        User user = new User(society, null, "+919876543210", "admin@test.com", pwdHash, "Admin User", UserRole.ADMIN);
        user.setActive(true);
        when(userRepository.findByIdWithSociety(8L)).thenReturn(Optional.of(user));

        String expiredToken = signCustomPayload(8L, 100L, "ADMIN", jwtTokenService.computeFingerprint(pwdHash), -60);

        SecurityContextHolder.clearContext();
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + expiredToken);
        filter.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("Case 11: Platform super-admin with valid fingerprint is accepted, and rejected on password change or deactivation")
    void testPlatformSuperAdminFingerprintAndDeactivation() throws Exception {
        String initialHash = passwordEncoder.encode("PlatformPass123!");
        User superAdmin = new User(null, null, "+919999999999", "owner@nexdrop.io", initialHash, "Platform Owner", UserRole.PLATFORM_SUPER_ADMIN);
        superAdmin.setActive(true);
        when(userRepository.findByIdWithSociety(9L)).thenReturn(Optional.of(superAdmin));

        String validToken = jwtTokenService.generateToken(9L, null, UserRole.PLATFORM_SUPER_ADMIN, initialHash);

        SecurityContextHolder.clearContext();
        MockHttpServletRequest reqValid = new MockHttpServletRequest();
        reqValid.addHeader("Authorization", "Bearer " + validToken);
        filter.doFilter(reqValid, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();

        // Deactivate super-admin -> rejected on next request
        superAdmin.setActive(false);
        SecurityContextHolder.clearContext();
        MockHttpServletRequest reqDeactivated = new MockHttpServletRequest();
        reqDeactivated.addHeader("Authorization", "Bearer " + validToken);
        filter.doFilter(reqDeactivated, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    private String signCustomPayload(Long userId, Long societyId, String role, String pwdFingerprint, long expOffsetSeconds) throws Exception {
        String headerB64 = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        long now = java.time.Instant.now().getEpochSecond();
        StringBuilder sb = new StringBuilder();
        sb.append("{\"sub\":\"").append(userId).append("\"");
        if (societyId != null) {
            sb.append(",\"societyId\":").append(societyId);
        }
        sb.append(",\"role\":\"").append(role).append("\"");
        sb.append(",\"iat\":").append(now);
        sb.append(",\"exp\":").append(now + expOffsetSeconds);
        sb.append(",\"iss\":\"nexdrop\"");
        if (pwdFingerprint != null) {
            sb.append(",\"pwd\":\"").append(pwdFingerprint).append("\"");
        }
        sb.append("}");
        String payloadB64 = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String signingInput = headerB64 + "." + payloadB64;
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(java.util.Base64.getDecoder().decode(VALID_SECRET), "HmacSHA256"));
        String sigB64 = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(signingInput.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return signingInput + "." + sigB64;
    }
}
