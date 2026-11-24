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
 * Service managing user authentication, credential verification, resident registration,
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

    @Value("${nexdrop.security.bootstrap-secret:nexdrop-operator-bootstrap-token-2026}")
    private String configuredBootstrapSecret;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            LoginRateLimiter loginRateLimiter,
            SocietyRepository societyRepository,
            ApartmentUnitRepository unitRepository,
            SystemBootstrapRepository systemBootstrapRepository,
            StaffInvitationRepository staffInvitationRepository,
            AccountAuditService accountAuditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.loginRateLimiter = loginRateLimiter;
        this.societyRepository = societyRepository;
        this.unitRepository = unitRepository;
        this.systemBootstrapRepository = systemBootstrapRepository;
        this.staffInvitationRepository = staffInvitationRepository;
        this.accountAuditService = accountAuditService;
    }

    /**
     * Authenticates a user by phone number and password, generating a signed JWT access token.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        return login(request, "127.0.0.1");
    }

    /**
     * Authenticates a user by phone number and password with rate limiting protection.
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request, String clientIp) {
        String phone = request.phoneNumber().trim();

        // 1. Defend against brute force before executing DB lookup or password hashing
        loginRateLimiter.checkRateLimit(clientIp, phone);

        try {
            User user = findUserForLogin(request.societyId(), phone, request.password())
                    .orElseThrow(() -> new BadCredentialsException("Invalid phone number or password"));

            if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
                throw new BadCredentialsException("Invalid phone number or password");
            }

            if (!user.isActive()) {
                boolean isPending = staffInvitationRepository.findByUserIdAndStatus(user.getId(), InvitationStatus.PENDING).isPresent();
                if (isPending) {
                    throw new DisabledException("Account is pending activation. Please use your activation invitation link.");
                }
                throw new DisabledException("User account is inactive. Please contact your society administrator.");
            }

            if (request.expectedRole() != null && user.getRole() != request.expectedRole()) {
                throw new AccessDeniedException(
                        "Access denied: Account role " + user.getRole() + " is not authorized for the " + request.expectedRole() + " portal."
                );
            }

            // Successful authentication clears phone failure count
            loginRateLimiter.recordSuccess(clientIp, phone);

            String accessToken = jwtTokenService.generateToken(user.getId(), user.getSociety().getId(), user.getRole());
            UserProfileResponse profile = UserProfileResponse.fromUser(user);

            return new LoginResponse(accessToken, jwtTokenService.getExpirationSeconds(), profile);
        } catch (BadCredentialsException ex) {
            loginRateLimiter.recordFailure(clientIp, phone);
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
                        // If society does not have pre-created unit, create entry if building exists or fallback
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
                UserRole.RESIDENT
        );
        user.setActive(true);

        User saved = userRepository.save(user);

        accountAuditService.recordAction(
                society,
                saved.getId(),
                saved.getId(),
                "RESIDENT_REGISTERED",
                "RESIDENT",
                "Resident registered successfully" + (unit != null ? " for flat " + unit.getUnitNumber() : ""),
                clientIp
        );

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
                : (request.bootstrapSecret() != null ? request.bootstrapSecret().trim() : "");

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
            throw new AccessDeniedException("An administrator account already exists. Bootstrap is permanently closed.");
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
                UserRole.ADMIN
        );
        admin.setActive(true);
        User savedAdmin = userRepository.save(admin);

        // Lock bootstrap permanently
        SystemBootstrap bootstrapRecord = new SystemBootstrap(
                "INITIAL_ADMIN",
                true,
                LocalDateTime.now(),
                savedAdmin
        );
        systemBootstrapRepository.save(bootstrapRecord);

        accountAuditService.recordAction(
                society,
                savedAdmin.getId(),
                savedAdmin.getId(),
                "ADMIN_BOOTSTRAPPED",
                "ADMIN",
                "Initial system administrator provisioned via operator bootstrap",
                clientIp
        );

        log.info("System administrator bootstrapped successfully: ID [{}] in society [{}]", savedAdmin.getId(), society.getId());
        return UserProfileResponse.fromUser(savedAdmin);
    }

    /**
     * Inspects a staff invitation by raw token (safe public details, no secrets exposed).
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
        if (invitation.getStatus() == InvitationStatus.EXPIRED || invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("This invitation has expired. Please contact your society administrator for a new invitation.");
        }

        return new InvitationDetailsResponse(
                invitation.getFullName(),
                invitation.getEmail(),
                invitation.getPhoneNumber(),
                invitation.getRole(),
                invitation.getSociety().getName(),
                invitation.getExpiresAt()
        );
    }

    /**
     * Activates a staff member account using their single-use token and sets their password.
     */
    @Transactional
    public UserProfileResponse activateStaffAccount(ActivateAccountRequest request, String clientIp) {
        String tokenHash = hashToken(request.token());
        StaffInvitation invitation = staffInvitationRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ResourceNotFoundException("Invalid or unrecognized activation token"));

        if (invitation.getStatus() != InvitationStatus.PENDING || invitation.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("Invitation is invalid, expired, or has already been used");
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
                "Staff account activated and credentials established",
                clientIp
        );

        log.info("Staff member activated account: ID [{}] role [{}] in society [{}]", savedUser.getId(), invitation.getRole(), invitation.getSociety().getId());
        return UserProfileResponse.fromUser(savedUser);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentUserProfile(NexDropPrincipal principal) {
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + principal.userId()));

        if (!user.getSociety().getId().equals(principal.societyId())) {
            throw new IllegalStateException("Security principal society does not match database record");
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
                .orElseGet(() -> societyRepository.save(new Society("The Grove Residences", "GROVE", "100 Residency Road", "Bengaluru")));
    }

    private Optional<User> findUserForLogin(Long societyId, String phone, String rawPassword) {
        if (societyId != null) {
            return userRepository.findBySocietyIdAndPhoneNumber(societyId, phone);
        }

        List<User> users = userRepository.findByPhoneNumber(phone);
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
