package com.nexdrop.security.auth;

import com.nexdrop.domain.admin.model.InvitationStatus;
import com.nexdrop.domain.admin.model.StaffInvitation;
import com.nexdrop.domain.admin.model.SystemBootstrap;
import com.nexdrop.domain.admin.repository.StaffInvitationRepository;
import com.nexdrop.domain.admin.repository.SystemBootstrapRepository;
import com.nexdrop.domain.admin.service.AccountAuditService;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.exception.ResourceNotFoundException;
import com.nexdrop.security.auth.dto.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Service managing user authentication, credential verification, resident
 * registration,
 * initial administrator bootstrapping, and staff invitation activation.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final LoginRateLimiter loginRateLimiter;
    private final SocietyRepository societyRepository;
    private final ApartmentUnitRepository unitRepository;
    private final SystemBootstrapRepository systemBootstrapRepository;
    private final StaffInvitationRepository staffInvitationRepository;
    private final AccountAuditService accountAuditService;
    private final com.nexdrop.domain.platform.repository.PlatformBootstrapRepository platformBootstrapRepository;
    private final com.nexdrop.domain.platform.repository.PlatformAuditLogRepository platformAuditLogRepository;

    @Value("${nexdrop.security.bootstrap-secret:nexdrop-operator-bootstrap-token-2026}")
    private String configuredBootstrapSecret;

    @Value("${nexdrop.security.platform-bootstrap-secret:nexdrop-platform-superadmin-secret-2026}")
    private String configuredPlatformBootstrapSecret;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            LoginRateLimiter loginRateLimiter,
            SocietyRepository societyRepository,
            ApartmentUnitRepository unitRepository,
            SystemBootstrapRepository systemBootstrapRepository,
            StaffInvitationRepository staffInvitationRepository,
            AccountAuditService accountAuditService,
            com.nexdrop.domain.platform.repository.PlatformBootstrapRepository platformBootstrapRepository,
            com.nexdrop.domain.platform.repository.PlatformAuditLogRepository platformAuditLogRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.loginRateLimiter = loginRateLimiter;
        this.societyRepository = societyRepository;
        this.unitRepository = unitRepository;
        this.systemBootstrapRepository = systemBootstrapRepository;
        this.staffInvitationRepository = staffInvitationRepository;
        this.accountAuditService = accountAuditService;
        this.platformBootstrapRepository = platformBootstrapRepository;
        this.platformAuditLogRepository = platformAuditLogRepository;
    }

    /**
     * Authenticates a user by phone number and password, generating a signed JWT
     * access token.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        return login(request, "127.0.0.1");
    }

    /**
     * Authenticates a user by phone number and password with rate limiting
     * protection.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request, String clientIp) {
        String identifier = request.resolveIdentifier();
        if (identifier.isBlank()) {
            throw new BadCredentialsException("Phone number or Staff Login ID is required");
        }

        // 1. Defend against brute force before executing DB lookup or password hashing
        loginRateLimiter.checkRateLimit(clientIp, identifier);

        try {
            User user = findUserForLogin(request.societyId(), identifier, request.password())
                    .orElseThrow(() -> new BadCredentialsException("Invalid phone number or password"));

            if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
                throw new BadCredentialsException("Invalid phone number or password");
            }

            if (!user.isActive()) {
                boolean isPending = staffInvitationRepository
                        .findByUserIdAndStatus(user.getId(), InvitationStatus.PENDING).isPresent();
                if (isPending) {
                    throw new DisabledException(
                            "Account is pending activation. Please use your activation invitation link.");
                }
                throw new DisabledException("User account is inactive. Please contact your society administrator.");
            }

            if (user.getSociety() != null) {
                com.nexdrop.domain.user.model.Society soc = user.getSociety();
                if (soc.getStatus() == com.nexdrop.domain.user.model.SocietyStatus.REJECTED) {
                    String reason = soc.getRejectionReason() != null ? soc.getRejectionReason() : "Please contact NexDrop platform support.";
                    throw new DisabledException("Society application has been rejected: " + reason);
                }
                if (soc.getStatus() == com.nexdrop.domain.user.model.SocietyStatus.SUSPENDED || !soc.isActive()) {
                    throw new DisabledException("Society has been suspended. Please contact NexDrop platform support.");
                }
            }

            if (request.expectedRole() != null && user.getRole() != request.expectedRole()) {
                // Defend against role enumeration and credential oracle
                loginRateLimiter.recordFailure(clientIp, identifier);
                throw new BadCredentialsException("Invalid phone number or password");
            }

            // Successful authentication clears identifier failure count
            loginRateLimiter.recordSuccess(clientIp, identifier);

            Long societyId = user.getSociety() != null ? user.getSociety().getId() : null;
            String accessToken = jwtTokenService.generateToken(user.getId(), societyId, user.getRole(), user.getPasswordHash());
            UserProfileResponse profile = UserProfileResponse.fromUser(user);

            return new LoginResponse(accessToken, jwtTokenService.getExpirationSeconds(), profile);
        } catch (BadCredentialsException ex) {
            loginRateLimiter.recordFailure(clientIp, identifier);
            throw ex;
        }
    }

    /**
     * Self-registration for residents. Always assigns RESIDENT role server-side.
     */
    @Transactional
    public UserProfileResponse registerResident(ResidentRegistrationRequest request, String clientIp) {
        String fullName = request.fullName().trim();
        String phone = request.phoneNumber().trim();
        String email = request.email() != null ? request.email().trim() : null;

        validatePasswordStrength(request.password());

        Society society = resolveSociety(request.societyId());

        if (userRepository.existsBySocietyIdAndPhoneNumber(society.getId(), phone)) {
            throw new IllegalArgumentException("Phone number " + phone + " is already registered in this society");
        }

        if (email != null && !email.isBlank() && userRepository.existsBySocietyIdAndEmail(society.getId(), email)) {
            throw new IllegalArgumentException("Email " + email + " is already registered in this society");
        }

        ApartmentUnit unit = null;
        if (request.unitNumber() != null && !request.unitNumber().isBlank()) {
            String uNum = request.unitNumber().trim();
            unit = unitRepository.findBySocietyIdAndUnitNumber(society.getId(), uNum)
                    .orElseGet(() -> {
                        // If society does not have pre-created unit, create entry if building exists or
                        // fallback
                        return null;
                    });
        }

        String encodedPassword = passwordEncoder.encode(request.password());
        User user = new User(
                society,
                unit,
                phone,
                email,
                encodedPassword,
                fullName,
                UserRole.RESIDENT);
        user.setActive(true);
        user.setUnitVerified(false);

        User saved = userRepository.save(user);

        accountAuditService.recordAction(
                society,
                saved.getId(),
                saved.getId(),
                "RESIDENT_REGISTERED",
                "RESIDENT",
                "Resident registered successfully"
                        + (unit != null ? " for flat " + unit.getUnitNumber() + " (pending unit verification)"
                                : " (no unit assigned)"),
                clientIp);

        log.info("Resident registered: ID [{}], phone [{}] in society [{}]", saved.getId(), phone, society.getId());
        return UserProfileResponse.fromUser(saved);
    }

    /**
     * Initial Administrator Bootstrap.
     * Can only be executed ONCE when no administrator exists.
     * Protected by the operator bootstrap authorization secret.
     */
    @Transactional
    public UserProfileResponse bootstrapAdmin(AdminBootstrapRequest request, String secretFromHeader, String clientIp) {
        String candidateSecret = (secretFromHeader != null && !secretFromHeader.isBlank())
                ? secretFromHeader.trim()
                : "";

        if (candidateSecret.isBlank() || !candidateSecret.equals(configuredBootstrapSecret.trim())) {
            throw new AccessDeniedException("Invalid or missing operator bootstrap authorization token");
        }

        // 1. Check permanent database bootstrap lock
        if (systemBootstrapRepository.existsByBootstrapKeyAndIsCompletedTrue("INITIAL_ADMIN")) {
            throw new AccessDeniedException("System bootstrap has already been completed and is permanently closed.");
        }

        // 2. Check if an admin user already exists
        if (userRepository.countByRole(UserRole.ADMIN) > 0) {
            // Permanently close bootstrap record
            systemBootstrapRepository.save(new SystemBootstrap("INITIAL_ADMIN", true, LocalDateTime.now(), null));
            throw new AccessDeniedException(
                    "An administrator account already exists. Bootstrap is permanently closed.");
        }

        validatePasswordStrength(request.password());

        Society society = resolveSociety(request.societyId());
        String phone = request.phoneNumber().trim();
        String email = request.email() != null ? request.email().trim() : null;

        if (userRepository.existsBySocietyIdAndPhoneNumber(society.getId(), phone)) {
            throw new IllegalArgumentException("Phone number " + phone + " is already registered in this society");
        }

        User admin = new User(
                society,
                null,
                phone,
                email,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                UserRole.ADMIN);
        admin.setActive(true);
        User savedAdmin = userRepository.save(admin);

        // Lock bootstrap permanently
        SystemBootstrap bootstrapRecord = new SystemBootstrap(
                "INITIAL_ADMIN",
                true,
                LocalDateTime.now(),
                savedAdmin);
        systemBootstrapRepository.save(bootstrapRecord);

        accountAuditService.recordAction(
                society,
                savedAdmin.getId(),
                savedAdmin.getId(),
                "ADMIN_BOOTSTRAPPED",
                "ADMIN",
                "Initial system administrator provisioned via operator bootstrap",
                clientIp);

        log.info("System administrator bootstrapped successfully: ID [{}] in society [{}]", savedAdmin.getId(),
                society.getId());
        return UserProfileResponse.fromUser(savedAdmin);
    }

    /**
     * Inspects a staff invitation or password reset by raw token (safe public
     * details, no secrets exposed).
     */
    @Transactional(readOnly = true)
    public InvitationDetailsResponse getInvitationDetails(String rawToken) {
        String tokenHash = hashToken(rawToken);
        StaffInvitation invitation = staffInvitationRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ResourceNotFoundException("Invalid or unrecognized activation token"));

        if (invitation.getStatus() == InvitationStatus.ACTIVATED) {
            throw new IllegalStateException("This invitation has already been used to activate an account.");
        }
        if (invitation.getStatus() == InvitationStatus.REVOKED) {
            throw new IllegalStateException("This invitation has been revoked by your society administrator.");
        }
        if (invitation.getStatus() == InvitationStatus.EXPIRED
                || invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException(
                    "This invitation has expired. Please contact your society administrator for a new invitation.");
        }

        String staffId = invitation.getStaffLoginId() != null ? invitation.getStaffLoginId()
                : (invitation.getUser() != null ? invitation.getUser().getStaffLoginId() : null);

        return new InvitationDetailsResponse(
                invitation.getFullName(),
                invitation.getEmail(),
                invitation.getPhoneNumber(),
                invitation.getRole(),
                invitation.getSociety().getName(),
                invitation.getExpiresAt(),
                staffId,
                invitation.getInvitationType() != null ? invitation.getInvitationType()
                        : com.nexdrop.domain.admin.model.InvitationType.ACTIVATION);
    }

    /**
     * Activates a staff member account using their single-use token and sets their
     * password.
     */
    @Transactional
    public UserProfileResponse activateStaffAccount(ActivateAccountRequest request, String clientIp) {
        String tokenHash = hashToken(request.token());
        StaffInvitation invitation = staffInvitationRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ResourceNotFoundException("Invalid or unrecognized activation token"));

        if (invitation.getStatus() != InvitationStatus.PENDING
                || invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("Invitation is invalid, expired, or has already been used");
        }

        if (invitation.getInvitationType() != null
                && invitation.getInvitationType() != com.nexdrop.domain.admin.model.InvitationType.ACTIVATION
                && invitation.getInvitationType() != com.nexdrop.domain.admin.model.InvitationType.PASSWORD_RESET) {
            throw new IllegalStateException(
                    "This invitation token is not valid for account activation or credential establishment");
        }

        if (request.staffLoginId() != null && !request.staffLoginId().isBlank()) {
            String expectedId = invitation.getStaffLoginId() != null ? invitation.getStaffLoginId()
                    : invitation.getUser().getStaffLoginId();
            if (expectedId != null && !expectedId.equalsIgnoreCase(request.staffLoginId().trim())) {
                throw new IllegalArgumentException("Staff Login ID does not match invitation record");
            }
        }

        validatePasswordStrength(request.password());

        User user = invitation.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setActive(true);
        User savedUser = userRepository.save(user);

        invitation.setStatus(InvitationStatus.ACTIVATED);
        invitation.setActivatedAt(LocalDateTime.now());
        staffInvitationRepository.save(invitation);

        accountAuditService.recordAction(
                invitation.getSociety(),
                savedUser.getId(),
                savedUser.getId(),
                "STAFF_ACTIVATED",
                invitation.getRole().name(),
                "Staff account activated and credentials established (Staff ID: " + savedUser.getStaffLoginId() + ")",
                clientIp);

        log.info("Staff member activated account: ID [{}] role [{}] staffId [{}] in society [{}]",
                savedUser.getId(), invitation.getRole(), savedUser.getStaffLoginId(), invitation.getSociety().getId());
        return UserProfileResponse.fromUser(savedUser);
    }

    /**
     * Authenticated staff password change with current password verification.
     */
    @Transactional
    public UserProfileResponse changeStaffPassword(Long userId, String currentPassword, String newPassword,
            String clientIp) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        if (!user.isActive()) {
            throw new DisabledException("User account is inactive");
        }

        if (user.getRole() != UserRole.ADMIN && user.getRole() != UserRole.RECEPTION && user.getRole() != UserRole.RUNNER) {
            throw new IllegalArgumentException("Staff password change is only applicable to staff and administrator roles");
        }

        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BadCredentialsException("Current password is incorrect");
        }

        validatePasswordStrength(newPassword);

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(false);
        user.setTokenInvalidatedAt(LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        User saved = userRepository.save(user);

        accountAuditService.recordAction(
                user.getSociety(),
                user.getId(),
                user.getId(),
                "STAFF_PASSWORD_CHANGED",
                user.getRole().name(),
                "Staff member changed their own password securely",
                clientIp);

        return UserProfileResponse.fromUser(saved);
    }

    /**
     * Unauthenticated staff password reset consumption with single-use reset code
     * issued by Admin.
     */
    @Transactional
    public UserProfileResponse consumeStaffPasswordReset(
            com.nexdrop.security.auth.dto.ResetPasswordWithCodeRequest request, String clientIp) {
        String tokenHash = hashToken(request.resetCode());
        StaffInvitation invitation = staffInvitationRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ResourceNotFoundException("Invalid or unrecognized password reset code"));

        if (invitation.getStatus() != InvitationStatus.PENDING
                || invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("Password reset code is invalid, expired, or has already been used");
        }

        if (invitation.getInvitationType() != com.nexdrop.domain.admin.model.InvitationType.PASSWORD_RESET) {
            throw new IllegalStateException("This token is not a password reset code");
        }

        String staffId = request.staffLoginId().trim();
        String expectedId = invitation.getStaffLoginId() != null ? invitation.getStaffLoginId()
                : invitation.getUser().getStaffLoginId();
        if (expectedId != null && !expectedId.equalsIgnoreCase(staffId)) {
            throw new IllegalArgumentException("Staff Login ID does not match the reset code");
        }

        validatePasswordStrength(request.newPassword());

        User user = invitation.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setActive(true);
        user.setTokenInvalidatedAt(LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        User savedUser = userRepository.save(user);

        invitation.setStatus(InvitationStatus.ACTIVATED);
        invitation.setActivatedAt(LocalDateTime.now());
        staffInvitationRepository.save(invitation);

        accountAuditService.recordAction(
                invitation.getSociety(),
                savedUser.getId(),
                savedUser.getId(),
                "STAFF_PASSWORD_RESET_COMPLETED",
                invitation.getRole().name(),
                "Staff password reset completed with one-time code (Staff ID: " + savedUser.getStaffLoginId() + ")",
                clientIp);

        return UserProfileResponse.fromUser(savedUser);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentUserProfile(NexDropPrincipal principal) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + principal.userId()));

        if (principal.role() != UserRole.PLATFORM_SUPER_ADMIN) {
            if (user.getSociety() == null || !user.getSociety().getId().equals(principal.societyId())) {
                throw new IllegalStateException("Security principal society does not match database record");
            }
        }

        return UserProfileResponse.fromUser(user);
    }

    public static String hashToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Token cannot be blank");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 digest algorithm not available", e);
        }
    }

    private void validatePasswordStrength(String password) {
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters long");
        }
        boolean hasLetter = password.chars().anyMatch(Character::isLetter);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        if (!hasLetter || !hasDigit) {
            throw new IllegalArgumentException("Password must contain both letters and numbers");
        }
    }

    private Society resolveSociety(Long societyId) {
        if (societyId != null) {
            return societyRepository.findById(societyId)
                    .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));
        }
        return societyRepository.findAll().stream().findFirst()
                .orElseGet(() -> societyRepository
                        .save(new Society("The Grove Residences", "GROVE", "100 Residency Road", "Bengaluru")));
    }

    @Transactional
    public UserProfileResponse bootstrapPlatformSuperAdmin(
            com.nexdrop.domain.platform.dto.PlatformBootstrapRequest request, String secretFromHeader,
            String clientIp) {
        String candidateSecret = (secretFromHeader != null && !secretFromHeader.isBlank())
                ? secretFromHeader.trim()
                : "";

        if (candidateSecret.isBlank() || !candidateSecret.equals(configuredPlatformBootstrapSecret.trim())) {
            throw new AccessDeniedException("Invalid or missing platform operator bootstrap authorization token");
        }

        // 1. Check if platform bootstrap has already completed
        if (platformBootstrapRepository.existsByIsCompletedTrue()) {
            throw new AccessDeniedException("Platform bootstrap has already been completed and is permanently closed.");
        }

        // 2. Check if a PLATFORM_SUPER_ADMIN already exists
        if (userRepository.countByRole(UserRole.PLATFORM_SUPER_ADMIN) > 0) {
            com.nexdrop.domain.platform.model.PlatformBootstrap closed = new com.nexdrop.domain.platform.model.PlatformBootstrap(
                    "PLATFORM_SUPER_ADMIN");
            closed.complete(null);
            platformBootstrapRepository.save(closed);
            throw new AccessDeniedException("A Platform Super Admin already exists. Bootstrap is permanently closed.");
        }

        validatePasswordStrength(request.password());

        String email = request.email().trim().toLowerCase();
        String phone = request.phoneNumber().trim();

        User superAdmin = new User(
                null,
                null,
                phone,
                email,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                UserRole.PLATFORM_SUPER_ADMIN);
        superAdmin.setActive(true);
        User saved = userRepository.save(superAdmin);

        com.nexdrop.domain.platform.model.PlatformBootstrap bootstrap = new com.nexdrop.domain.platform.model.PlatformBootstrap(
                "PLATFORM_SUPER_ADMIN");
        bootstrap.complete(saved);
        platformBootstrapRepository.save(bootstrap);

        platformAuditLogRepository.save(new com.nexdrop.domain.platform.model.PlatformAuditLog(
                saved,
                "PLATFORM_SUPER_ADMIN_BOOTSTRAPPED",
                "USER",
                String.valueOf(saved.getId()),
                "Initial Platform Super Admin provisioned via operator bootstrap",
                clientIp));

        log.info("Platform Super Admin bootstrapped successfully: ID [{}] email [{}]", saved.getId(), saved.getEmail());
        return UserProfileResponse.fromUser(saved);
    }

    @Transactional(readOnly = true)
    public LoginResponse platformLogin(LoginRequest request, String clientIp) {
        String identifier = request.resolveIdentifier();
        if (identifier.isBlank()) {
            throw new BadCredentialsException("Email or phone number is required");
        }

        loginRateLimiter.checkRateLimit(clientIp, identifier);

        try {
            User user = findUserForLogin(null, identifier, request.password())
                    .orElseThrow(() -> new BadCredentialsException("Invalid platform administrator credentials"));

            if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
                throw new BadCredentialsException("Invalid platform administrator credentials");
            }

            if (user.getRole() != UserRole.PLATFORM_SUPER_ADMIN) {
                loginRateLimiter.recordFailure(clientIp, identifier);
                throw new BadCredentialsException("Invalid platform administrator credentials");
            }

            if (!user.isActive()) {
                throw new DisabledException("Platform Super Admin account is inactive.");
            }

            loginRateLimiter.recordSuccess(clientIp, identifier);

            String accessToken = jwtTokenService.generateToken(user.getId(), null, user.getRole(), user.getPasswordHash());
            UserProfileResponse profile = UserProfileResponse.fromUser(user);

            return new LoginResponse(accessToken, jwtTokenService.getExpirationSeconds(), profile);
        } catch (BadCredentialsException ex) {
            loginRateLimiter.recordFailure(clientIp, identifier);
            throw ex;
        }
    }

    private Optional<User> findUserForLogin(Long societyId, String identifier, String rawPassword) {
        // 1. First check if identifier matches a unique Staff Login ID
        Optional<User> byStaffId = userRepository.findByStaffLoginId(identifier);
        if (byStaffId.isPresent()) {
            User staff = byStaffId.get();
            if (societyId != null && staff.getSociety() != null && !staff.getSociety().getId().equals(societyId)) {
                return Optional.empty();
            }
            return byStaffId;
        }

        // 2. Check if identifier looks like an email address
        if (identifier.contains("@")) {
            Optional<User> byEmail = userRepository.findByEmail(identifier.trim().toLowerCase());
            if (byEmail.isPresent()) {
                User u = byEmail.get();
                if (societyId != null && u.getSociety() != null && !u.getSociety().getId().equals(societyId)) {
                    return Optional.empty();
                }
                return byEmail;
            }
        }

        // 3. Otherwise fall back to phone number lookup
        if (societyId != null) {
            return userRepository.findBySocietyIdAndPhoneNumber(societyId, identifier);
        }

        List<User> users = userRepository.findByPhoneNumber(identifier);
        if (users.isEmpty()) {
            return Optional.empty();
        }
        if (users.size() == 1) {
            return Optional.of(users.get(0));
        }

        return users.stream()
                .filter(u -> passwordEncoder.matches(rawPassword, u.getPasswordHash()))
                .findFirst();
    }
}
