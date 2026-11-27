package com.nexdrop.domain.platform.service;

import com.nexdrop.domain.admin.model.InvitationType;
import com.nexdrop.domain.admin.model.StaffInvitation;
import com.nexdrop.domain.admin.repository.StaffInvitationRepository;
import com.nexdrop.domain.admin.service.StaffIdGenerator;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.platform.dto.*;
import com.nexdrop.domain.platform.model.PlatformAuditLog;
import com.nexdrop.domain.platform.model.RegistrationRequestStatus;
import com.nexdrop.domain.platform.model.SocietyRegistrationRequest;
import com.nexdrop.domain.platform.repository.PlatformAuditLogRepository;
import com.nexdrop.domain.platform.repository.SocietyRegistrationRequestRepository;
import com.nexdrop.domain.support.model.SupportIssuePriority;
import com.nexdrop.domain.support.model.SupportIssueStatus;
import com.nexdrop.domain.support.repository.SupportIssueRepository;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.SocietyStatus;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.exception.ResourceNotFoundException;
import com.nexdrop.security.auth.AuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class PlatformService {

        private static final Logger log = LoggerFactory.getLogger(PlatformService.class);

        private final SocietyRegistrationRequestRepository registrationRequestRepository;
        private final SocietyRepository societyRepository;
        private final UserRepository userRepository;
        private final StaffInvitationRepository staffInvitationRepository;
        private final ParcelRepository parcelRepository;
        private final SupportIssueRepository supportIssueRepository;
        private final PlatformAuditLogRepository platformAuditLogRepository;
        private final StaffIdGenerator staffIdGenerator;
        private final PasswordEncoder passwordEncoder;

        public PlatformService(
                        SocietyRegistrationRequestRepository registrationRequestRepository,
                        SocietyRepository societyRepository,
                        UserRepository userRepository,
                        StaffInvitationRepository staffInvitationRepository,
                        ParcelRepository parcelRepository,
                        SupportIssueRepository supportIssueRepository,
                        PlatformAuditLogRepository platformAuditLogRepository,
                        StaffIdGenerator staffIdGenerator,
                        PasswordEncoder passwordEncoder) {
                this.registrationRequestRepository = registrationRequestRepository;
                this.societyRepository = societyRepository;
                this.userRepository = userRepository;
                this.staffInvitationRepository = staffInvitationRepository;
                this.parcelRepository = parcelRepository;
                this.supportIssueRepository = supportIssueRepository;
                this.platformAuditLogRepository = platformAuditLogRepository;
                this.staffIdGenerator = staffIdGenerator;
                this.passwordEncoder = passwordEncoder;
        }

        /**
         * Public society self-registration with immediate administrator provisioning.
         * Provisions society with PENDING_REVIEW status and gives provisional
         * operational access.
         */
        @Transactional
        public SocietyRegistrationResponse submitRegistration(PublicSocietyRegistrationRequest request,
                        String clientIp) {
                String email = request.applicantEmail().trim().toLowerCase();
                String phone = request.applicantPhone().trim();
                String societyName = request.societyName().trim();

                // 1. Prevent duplicate society registrations
                if (societyRepository.existsByName(societyName)) {
                        throw new IllegalArgumentException("A society with the name '" + societyName
                                        + "' is already registered on NexDrop.");
                }

                // 2. Prevent duplicate administrator identities
                if (userRepository.findByEmail(email).isPresent()) {
                        throw new IllegalArgumentException("An administrator account with email " + email
                                        + " already exists on the platform.");
                }
                if (userRepository.findByPhoneNumber(phone).stream().anyMatch(
                                u -> u.getRole() == UserRole.ADMIN || u.getRole() == UserRole.PLATFORM_SUPER_ADMIN)) {
                        throw new IllegalArgumentException("An administrator account with phone number " + phone
                                        + " is already registered.");
                }

                // 3. Generate collision-resistant society code (e.g. SOC-SUNSHINE)
                String societyCode = generateUniqueSocietyCode(societyName);

                // 4. Create society record with PENDING_REVIEW status and active provisional
                // access
                Society society = new Society(
                                societyName,
                                societyCode,
                                request.address().trim(),
                                request.city().trim(),
                                request.state() != null ? request.state().trim() : "",
                                request.pincode() != null ? request.pincode().trim() : "");
                society.setStatus(SocietyStatus.PENDING_REVIEW);
                society.setActive(true);
                Society savedSociety = societyRepository.save(society);

                // 5. Generate collision-resistant unique permanent Staff Login ID for the
                // administrator (e.g. ADM-9021)
                String adminStaffLoginId = staffIdGenerator.generateStaffLoginId(UserRole.ADMIN);

                // 6. Generate secure high-entropy temporary password
                String temporaryPassword = generateSecureTemporaryPassword();

                // 7. Create Society Admin account with mandatory initial password-change
                // requirement
                User adminUser = new User(
                                savedSociety,
                                null,
                                phone,
                                email,
                                passwordEncoder.encode(temporaryPassword),
                                request.applicantName().trim(),
                                UserRole.ADMIN);
                adminUser.setStaffLoginId(adminStaffLoginId);
                adminUser.setMustChangePassword(true);
                adminUser.setActive(true);
                User savedAdmin = userRepository.save(adminUser);

                // 8. Record audit log and tracking request
                SocietyRegistrationRequest reqEntity = new SocietyRegistrationRequest(
                                societyName,
                                request.address().trim(),
                                request.city().trim(),
                                request.state() != null ? request.state().trim() : "",
                                request.pincode() != null ? request.pincode().trim() : "",
                                request.applicantName().trim(),
                                phone,
                                email,
                                request.unitCount(),
                                request.additionalNotes() != null ? request.additionalNotes().trim() : null);
                reqEntity.setCreatedSociety(savedSociety);
                reqEntity.setStatus(RegistrationRequestStatus.PENDING);
                SocietyRegistrationRequest savedReq = registrationRequestRepository.save(reqEntity);

                platformAuditLogRepository.save(new PlatformAuditLog(
                                savedAdmin,
                                "SOCIETY_REGISTERED_SELF_SERVICE",
                                "SOCIETY",
                                String.valueOf(savedSociety.getId()),
                                "Self-registered society '" + savedSociety.getName() + "' (Code: " + societyCode
                                                + ") with provisional access. Provisioned administrator "
                                                + adminStaffLoginId + " (" + email + ")",
                                clientIp));

                log.info("Society [{}] self-registered successfully. ID: [{}], Code: [{}], Admin ID: [{}]. Provisional access granted.",
                                savedSociety.getName(), savedSociety.getId(), societyCode, adminStaffLoginId);

                return new SocietyRegistrationResponse(
                                savedReq.getId(),
                                savedSociety.getName(),
                                savedSociety.getAddress(),
                                savedSociety.getCity(),
                                savedSociety.getState(),
                                savedSociety.getPincode(),
                                savedAdmin.getFullName(),
                                savedAdmin.getPhoneNumber(),
                                savedAdmin.getEmail(),
                                request.unitCount(),
                                request.additionalNotes(),
                                RegistrationRequestStatus.PENDING,
                                null,
                                savedSociety.getId(),
                                savedSociety.getCreatedAt(),
                                null,
                                "Society self-registered successfully. Administrator account provisioned with immediate provisional access.",
                                savedSociety.getId(),
                                savedSociety.getCode(),
                                SocietyStatus.PENDING_REVIEW.name(),
                                savedAdmin.getId(),
                                adminStaffLoginId,
                                temporaryPassword,
                                true);
        }

        /**
         * Approves a society application by society ID.
         */
        @Transactional
        public PlatformSocietyResponse approveSociety(Long societyId, Long superAdminUserId, String clientIp) {
                Society society = societyRepository.findById(societyId)
                                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));

                if (society.getStatus() != SocietyStatus.PENDING_REVIEW) {
                        throw new IllegalStateException("Society '" + society.getName() + "' is in status "
                                        + society.getStatus() + "; only PENDING_REVIEW societies can be approved.");
                }

                User superAdmin = userRepository.findById(superAdminUserId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Platform super admin not found: " + superAdminUserId));

                society.approve();
                Society saved = societyRepository.save(society);

                // Update associated registration request if one exists
                List<SocietyRegistrationRequest> requests = registrationRequestRepository
                                .findByCreatedSocietyId(societyId);
                for (SocietyRegistrationRequest req : requests) {
                        req.approve(superAdmin, saved);
                        registrationRequestRepository.save(req);
                }

                platformAuditLogRepository.save(new PlatformAuditLog(
                                superAdmin,
                                "SOCIETY_APPROVED",
                                "SOCIETY",
                                String.valueOf(societyId),
                                "Approved society onboarding for '" + saved.getName() + "' (Code: " + saved.getCode()
                                                + ")",
                                clientIp));

                log.info("Society [{}] ({}) approved by Super Admin [{}]", societyId, saved.getName(),
                                superAdminUserId);
                return mapToPlatformSocietyResponse(saved);
        }

        /**
         * Rejects a society application by society ID with mandatory reason.
         */
        @Transactional
        public PlatformSocietyResponse rejectSociety(Long societyId, SocietyRejectionRequest request,
                        Long superAdminUserId, String clientIp) {
                if (request.reason() == null || request.reason().isBlank()) {
                        throw new IllegalArgumentException("Rejection reason is mandatory");
                }

                Society society = societyRepository.findById(societyId)
                                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));

                if (society.getStatus() != SocietyStatus.PENDING_REVIEW) {
                        throw new IllegalStateException("Society '" + society.getName() + "' is in status "
                                        + society.getStatus() + "; only PENDING_REVIEW societies can be rejected.");
                }

                User superAdmin = userRepository.findById(superAdminUserId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Platform super admin not found: " + superAdminUserId));

                society.reject(request.reason().trim());
                Society saved = societyRepository.save(society);

                // Update associated registration request if one exists
                List<SocietyRegistrationRequest> requests = registrationRequestRepository
                                .findByCreatedSocietyId(societyId);
                for (SocietyRegistrationRequest req : requests) {
                        req.reject(superAdmin, request.reason().trim());
                        registrationRequestRepository.save(req);
                }

                platformAuditLogRepository.save(new PlatformAuditLog(
                                superAdmin,
                                "SOCIETY_REJECTED",
                                "SOCIETY",
                                String.valueOf(societyId),
                                "Rejected society application for '" + saved.getName() + "'. Reason: "
                                                + request.reason().trim(),
                                clientIp));

                log.warn("Society [{}] ({}) rejected by Super Admin [{}]. Reason: [{}]", societyId, saved.getName(),
                                superAdminUserId, request.reason().trim());
                return mapToPlatformSocietyResponse(saved);
        }

        /**
         * Backward-compatible approve method for legacy registration requests.
         */
        @Transactional
        public SocietyApprovalResponse approveApplication(Long requestId, Long superAdminUserId, String clientIp) {
                SocietyRegistrationRequest application = registrationRequestRepository.findById(requestId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Society registration request not found: " + requestId));

                if (application.getCreatedSociety() != null) {
                        approveSociety(application.getCreatedSociety().getId(), superAdminUserId, clientIp);
                        Society s = application.getCreatedSociety();
                        User admin = userRepository.findBySocietyIdAndRole(s.getId(), UserRole.ADMIN).stream()
                                        .findFirst().orElse(null);
                        return new SocietyApprovalResponse(
                                        application.getId(),
                                        s.getId(),
                                        s.getName(),
                                        s.getCode(),
                                        admin != null ? admin.getId() : null,
                                        admin != null ? admin.getStaffLoginId() : null,
                                        "APPROVED_DIRECTLY",
                                        "/admin/login.html",
                                        LocalDateTime.now().plusYears(1));
                }

                if (application.getStatus() != RegistrationRequestStatus.PENDING) {
                        throw new IllegalStateException("Application is in status " + application.getStatus()
                                        + "; only PENDING applications can be approved.");
                }

                User superAdmin = userRepository.findById(superAdminUserId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Platform super admin user not found: " + superAdminUserId));

                String societyCode = generateUniqueSocietyCode(application.getSocietyName());
                Society society = new Society(
                                application.getSocietyName(),
                                societyCode,
                                application.getAddress(),
                                application.getCity(),
                                application.getState(),
                                application.getPincode());
                society.setStatus(SocietyStatus.APPROVED);
                society.setActive(true);
                society.setApprovedAt(LocalDateTime.now());
                Society savedSociety = societyRepository.save(society);

                String adminStaffLoginId = staffIdGenerator.generateStaffLoginId(UserRole.ADMIN);
                String placeholderPassword = "TEMP_" + UUID.randomUUID().toString().substring(0, 8);
                User adminUser = new User(
                                savedSociety,
                                null,
                                application.getApplicantPhone(),
                                application.getApplicantEmail(),
                                passwordEncoder.encode(placeholderPassword),
                                application.getApplicantName(),
                                UserRole.ADMIN);
                adminUser.setActive(true);
                adminUser.setStaffLoginId(adminStaffLoginId);
                User savedAdmin = userRepository.save(adminUser);

                byte[] tokenBytes = new byte[32];
                new SecureRandom().nextBytes(tokenBytes);
                String rawToken = HexFormat.of().formatHex(tokenBytes);
                String tokenHash = AuthService.hashToken(rawToken);

                LocalDateTime expiresAt = LocalDateTime.now().plusHours(72);
                StaffInvitation invitation = new StaffInvitation(
                                savedSociety,
                                savedAdmin,
                                tokenHash,
                                UserRole.ADMIN,
                                application.getApplicantEmail(),
                                application.getApplicantName(),
                                application.getApplicantPhone(),
                                superAdmin,
                                expiresAt);
                invitation.setStaffLoginId(adminStaffLoginId);
                invitation.setInvitationType(InvitationType.ACTIVATION);
                staffInvitationRepository.save(invitation);

                application.approve(superAdmin, savedSociety);
                registrationRequestRepository.save(application);

                platformAuditLogRepository.save(new PlatformAuditLog(
                                superAdmin,
                                "SOCIETY_APPLICATION_APPROVED",
                                "SOCIETY",
                                String.valueOf(savedSociety.getId()),
                                "Approved society onboarding for '" + savedSociety.getName()
                                                + "' and provisioned admin " + adminStaffLoginId,
                                clientIp));

                String activationLink = "/activate-account.html#token=" + rawToken + "&staffId=" + adminStaffLoginId;
                return new SocietyApprovalResponse(
                                application.getId(),
                                savedSociety.getId(),
                                savedSociety.getName(),
                                savedSociety.getCode(),
                                savedAdmin.getId(),
                                adminStaffLoginId,
                                rawToken,
                                activationLink,
                                expiresAt);
        }

        /**
         * Backward-compatible reject method for legacy registration requests.
         */
        @Transactional
        public SocietyRegistrationResponse rejectApplication(Long requestId, SocietyRejectionRequest request,
                        Long superAdminUserId, String clientIp) {
                SocietyRegistrationRequest application = registrationRequestRepository.findById(requestId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Society registration request not found: " + requestId));

                if (application.getCreatedSociety() != null) {
                        rejectSociety(application.getCreatedSociety().getId(), request, superAdminUserId, clientIp);
                        return SocietyRegistrationResponse.fromEntity(application,
                                        "Registration application has been rejected.");
                }

                if (application.getStatus() != RegistrationRequestStatus.PENDING) {
                        throw new IllegalStateException("Application is in status " + application.getStatus()
                                        + "; only PENDING applications can be rejected.");
                }

                User superAdmin = userRepository.findById(superAdminUserId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Platform super admin user not found: " + superAdminUserId));

                application.reject(superAdmin, request.reason());
                SocietyRegistrationRequest saved = registrationRequestRepository.save(application);

                platformAuditLogRepository.save(new PlatformAuditLog(
                                superAdmin,
                                "SOCIETY_APPLICATION_REJECTED",
                                "REGISTRATION_REQUEST",
                                String.valueOf(requestId),
                                "Rejected society application for '" + application.getSocietyName() + "'. Reason: "
                                                + request.reason(),
                                clientIp));

                return SocietyRegistrationResponse.fromEntity(saved, "Registration application has been rejected.");
        }

        /**
         * Suspends a society with mandatory reason, immediately locking out its
         * members.
         */
        @Transactional
        public PlatformSocietyResponse suspendSociety(Long societyId, SuspendSocietyRequest request,
                        Long superAdminUserId, String clientIp) {
                Society society = societyRepository.findById(societyId)
                                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));

                if (!society.isActive() || society.getStatus() == SocietyStatus.SUSPENDED) {
                        throw new IllegalStateException("Society '" + society.getName() + "' is already suspended.");
                }

                User superAdmin = userRepository.findById(superAdminUserId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Platform super admin user not found: " + superAdminUserId));

                society.suspend(request.reason());
                Society saved = societyRepository.save(society);

                platformAuditLogRepository.save(new PlatformAuditLog(
                                superAdmin,
                                "SOCIETY_SUSPENDED",
                                "SOCIETY",
                                String.valueOf(societyId),
                                "Suspended society '" + society.getName() + "'. Reason: " + request.reason(),
                                clientIp));

                log.warn("Society [{}] ({}) suspended by Super Admin [{}]. Reason: [{}]", societyId, society.getName(),
                                superAdminUserId, request.reason());
                return mapToPlatformSocietyResponse(saved);
        }

        /**
         * Reactivates a suspended society.
         */
        @Transactional
        public PlatformSocietyResponse reactivateSociety(Long societyId, Long superAdminUserId, String clientIp) {
                Society society = societyRepository.findById(societyId)
                                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));

                if (society.isActive() && society.getStatus() == SocietyStatus.APPROVED) {
                        throw new IllegalStateException("Society '" + society.getName() + "' is already active.");
                }

                User superAdmin = userRepository.findById(superAdminUserId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Platform super admin user not found: " + superAdminUserId));

                society.reactivate();
                Society saved = societyRepository.save(society);

                platformAuditLogRepository.save(new PlatformAuditLog(
                                superAdmin,
                                "SOCIETY_REACTIVATED",
                                "SOCIETY",
                                String.valueOf(societyId),
                                "Reactivated society '" + society.getName() + "'",
                                clientIp));

                log.info("Society [{}] ({}) reactivated by Super Admin [{}]", societyId, society.getName(),
                                superAdminUserId);
                return mapToPlatformSocietyResponse(saved);
        }

        /**
         * Lists societies with optional status filter.
         */
        @Transactional(readOnly = true)
        public List<PlatformSocietyResponse> listSocieties(SocietyStatus status) {
                List<Society> societies = (status == null)
                                ? societyRepository.findAllByOrderByCreatedAtDesc()
                                : societyRepository.findByStatusOrderByCreatedAtDesc(status);
                return societies.stream()
                                .map(this::mapToPlatformSocietyResponse)
                                .toList();
        }

        @Transactional(readOnly = true)
        public List<PlatformSocietyResponse> listSocieties() {
                return listSocieties(null);
        }

        /**
         * Gets detailed society info by ID.
         */
        @Transactional(readOnly = true)
        public PlatformSocietyResponse getSocietyDetails(Long societyId) {
                Society society = societyRepository.findById(societyId)
                                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));
                return mapToPlatformSocietyResponse(society);
        }

        /**
         * Lists registration applications with optional status filter.
         */
        @Transactional(readOnly = true)
        public List<SocietyRegistrationResponse> listApplications(RegistrationRequestStatus status) {
                List<SocietyRegistrationRequest> list = (status == null)
                                ? registrationRequestRepository.findAllByOrderByCreatedAtDesc()
                                : registrationRequestRepository.findByStatusOrderByCreatedAtDesc(status);

                return list.stream()
                                .map(SocietyRegistrationResponse::fromEntity)
                                .toList();
        }

        /**
         * Retrieves application details by ID.
         */
        @Transactional(readOnly = true)
        public SocietyRegistrationResponse getApplicationDetails(Long id) {
                SocietyRegistrationRequest request = registrationRequestRepository.findById(id)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Society registration request not found: " + id));
                return SocietyRegistrationResponse.fromEntity(request);
        }

        /**
         * Returns platform-wide dashboard statistics derived from live database
         * metrics.
         */
        @Transactional(readOnly = true)
        public PlatformDashboardStatsResponse getDashboardStats() {
                long totalSocieties = societyRepository.count();
                long activeSocieties = societyRepository.countByStatus(SocietyStatus.APPROVED);
                long suspendedSocieties = societyRepository.countByStatus(SocietyStatus.SUSPENDED);
                long pendingApplications = societyRepository.countByStatus(SocietyStatus.PENDING_REVIEW);
                long approvedApplications = activeSocieties;
                long rejectedApplications = societyRepository.countByStatus(SocietyStatus.REJECTED);

                long totalAdmins = userRepository.countByRole(UserRole.ADMIN);
                long totalResidents = userRepository.countByRole(UserRole.RESIDENT);
                long totalStaff = userRepository
                                .countByRoleIn(List.of(UserRole.ADMIN, UserRole.RECEPTION, UserRole.RUNNER));

                long totalParcels = parcelRepository.count();
                long totalReceivedAtReception = parcelRepository.countByStatus(ParcelStatus.RECEIVED_AT_RECEPTION);
                long totalAssignedToRunners = parcelRepository.countByStatusIn(
                                List.of(ParcelStatus.SCHEDULED_FOR_DELIVERY, ParcelStatus.OUT_FOR_DELIVERY));
                long totalDeliveredParcels = parcelRepository.countByStatusIn(List.of(
                                ParcelStatus.DELIVERED_TO_DOORSTEP,
                                ParcelStatus.COLLECTED_AT_RECEPTION,
                                ParcelStatus.DELIVERED_DIRECT_RESIDENT_CONFIRMED));

                long openSupportIssues = supportIssueRepository.countByStatusIn(List.of(
                                SupportIssueStatus.OPEN,
                                SupportIssueStatus.IN_PROGRESS,
                                SupportIssueStatus.WAITING_FOR_RESPONSE));
                long criticalSupportIssues = supportIssueRepository.countByPriorityAndStatusIn(
                                SupportIssuePriority.CRITICAL,
                                List.of(SupportIssueStatus.OPEN, SupportIssueStatus.IN_PROGRESS,
                                                SupportIssueStatus.WAITING_FOR_RESPONSE));

                List<PlatformAuditLogResponse> recentEvents = platformAuditLogRepository
                                .findTop10ByOrderByCreatedAtDesc().stream()
                                .map(PlatformAuditLogResponse::fromEntity)
                                .toList();

                return new PlatformDashboardStatsResponse(
                                totalSocieties,
                                activeSocieties,
                                suspendedSocieties,
                                pendingApplications,
                                approvedApplications,
                                rejectedApplications,
                                totalAdmins,
                                totalResidents,
                                totalStaff,
                                totalParcels,
                                totalReceivedAtReception,
                                totalAssignedToRunners,
                                totalDeliveredParcels,
                                openSupportIssues,
                                criticalSupportIssues,
                                recentEvents);
        }

        /**
         * Lists platform compliance audit logs.
         */
        @Transactional(readOnly = true)
        public List<PlatformAuditLogResponse> listPlatformAuditLogs() {
                return platformAuditLogRepository.findAllByOrderByCreatedAtDesc().stream()
                                .map(PlatformAuditLogResponse::fromEntity)
                                .toList();
        }

        /**
         * Lists users associated with a specific society for the Platform Owner.
         */
        @Transactional(readOnly = true)
        public List<SocietyUserResponse> getSocietyUsers(Long societyId) {
                if (!societyRepository.existsById(societyId)) {
                        throw new ResourceNotFoundException("Society not found: " + societyId);
                }
                return userRepository.findBySocietyIdOrderByRoleAsc(societyId).stream()
                                .map(SocietyUserResponse::fromEntity)
                                .toList();
        }

        /**
         * Updates active/inactive status of a user within a society.
         */
        @Transactional
        public SocietyUserResponse updateSocietyUserStatus(Long societyId, Long userId, boolean active,
                        Long superAdminUserId, String clientIp) {
                User user = userRepository.findByIdAndSocietyId(userId, societyId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "User not found in society " + societyId + ": " + userId));

                user.setActive(active);
                User saved = userRepository.save(user);

                User superAdmin = userRepository.findById(superAdminUserId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Platform super admin not found: " + superAdminUserId));

                platformAuditLogRepository.save(new PlatformAuditLog(
                                superAdmin,
                                active ? "USER_ACTIVATED" : "USER_DEACTIVATED",
                                "USER",
                                String.valueOf(userId),
                                (active ? "Activated" : "Deactivated") + " user " + user.getFullName() + " ("
                                                + user.getRole() + ") in society " + societyId,
                                clientIp));

                return SocietyUserResponse.fromEntity(saved);
        }

        /**
         * Initiates a secure single-use password reset for a Society Admin.
         */
        @Transactional
        public SocietyAdminResetResponse resetSocietyAdminPassword(Long societyId, Long superAdminUserId,
                        String clientIp) {
                return resetSocietyAdminPassword(societyId, null, superAdminUserId, clientIp);
        }

        /**
         * Initiates a secure single-use password reset for a specific Society Admin (or the primary admin if adminUserId is null).
         */
        @Transactional
        public SocietyAdminResetResponse resetSocietyAdminPassword(Long societyId, Long adminUserId,
                        Long superAdminUserId, String clientIp) {
                Society society = societyRepository.findById(societyId)
                                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));

                List<User> admins = userRepository.findBySocietyIdAndRole(societyId, UserRole.ADMIN);
                if (admins.isEmpty()) {
                        throw new ResourceNotFoundException("No administrator found for society: " + society.getName());
                }

                User admin = adminUserId == null
                                ? admins.get(0)
                                : admins.stream()
                                                .filter(a -> a.getId().equals(adminUserId))
                                                .findFirst()
                                                .orElseThrow(() -> new ResourceNotFoundException(
                                                                "Administrator " + adminUserId + " not found for society: " + society.getName()));

                // Invalidate any existing pending invitations
                List<StaffInvitation> existing = staffInvitationRepository.findByUserId(admin.getId());
                for (StaffInvitation inv : existing) {
                        if (inv.getStatus() == com.nexdrop.domain.admin.model.InvitationStatus.PENDING) {
                                inv.revoke();
                                staffInvitationRepository.save(inv);
                        }
                }

                byte[] rawBytes = new byte[32];
                new SecureRandom().nextBytes(rawBytes);
                String rawToken = HexFormat.of().formatHex(rawBytes);
                String tokenHash = AuthService.hashToken(rawToken);

                LocalDateTime expiresAt = LocalDateTime.now().plusHours(24);
                StaffInvitation invitation = new StaffInvitation(
                                society,
                                admin,
                                tokenHash,
                                admin.getRole(),
                                admin.getEmail() != null ? admin.getEmail()
                                                : "admin@society" + society.getId() + ".internal",
                                admin.getFullName(),
                                admin.getPhoneNumber(),
                                userRepository.findById(superAdminUserId).orElse(null),
                                expiresAt);
                invitation.setStaffLoginId(admin.getStaffLoginId());
                invitation.setInvitationType(InvitationType.PASSWORD_RESET);
                staffInvitationRepository.save(invitation);

                User superAdmin = userRepository.findById(superAdminUserId)
                                .orElseThrow(() -> new ResourceNotFoundException(
                                                "Platform super admin not found: " + superAdminUserId));

                platformAuditLogRepository.save(new PlatformAuditLog(
                                superAdmin,
                                "ADMIN_PASSWORD_RESET_INITIATED",
                                "USER",
                                String.valueOf(admin.getId()),
                                "Initiated password reset for Admin " + admin.getFullName() + " ("
                                                + admin.getStaffLoginId() + ") of society " + society.getName(),
                                clientIp));

                String resetCode = rawToken.substring(0, 8).toUpperCase();
                String resetLink = "/activate-account.html#token=" + rawToken + "&staffId=" + admin.getStaffLoginId();

                return new SocietyAdminResetResponse(
                                admin.getId(),
                                admin.getStaffLoginId(),
                                admin.getFullName(),
                                resetCode,
                                resetLink,
                                "Password reset invitation generated. Valid for 24 hours.");
        }

        /**
         * Gets society-specific telemetry and monitoring metrics.
         */
        @Transactional(readOnly = true)
        public SocietyUsageMonitoringResponse getSocietyUsage(Long societyId) {
                Society society = societyRepository.findById(societyId)
                                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));

                long totalResidents = userRepository.countBySocietyIdAndRole(societyId, UserRole.RESIDENT);
                long totalStaff = userRepository.countBySocietyIdAndRole(societyId, UserRole.RECEPTION)
                                + userRepository.countBySocietyIdAndRole(societyId, UserRole.RUNNER);
                long totalAdmins = userRepository.countBySocietyIdAndRole(societyId, UserRole.ADMIN);

                long totalParcelsRegistered = parcelRepository.countBySocietyId(societyId);
                long parcelsReceivedAtReception = parcelRepository.countBySocietyIdAndStatus(societyId,
                                ParcelStatus.RECEIVED_AT_RECEPTION);
                long parcelsAssignedToRunners = parcelRepository.countBySocietyIdAndStatusIn(
                                societyId,
                                List.of(ParcelStatus.SCHEDULED_FOR_DELIVERY, ParcelStatus.OUT_FOR_DELIVERY));
                long completedDeliveries = parcelRepository.countBySocietyIdAndStatusIn(
                                societyId,
                                List.of(ParcelStatus.DELIVERED_TO_DOORSTEP, ParcelStatus.COLLECTED_AT_RECEPTION,
                                                ParcelStatus.DELIVERED_DIRECT_RESIDENT_CONFIRMED));
                long pendingDeliveries = parcelsReceivedAtReception + parcelsAssignedToRunners;
                long openSupportIssues = supportIssueRepository.countBySocietyIdAndStatusIn(
                                societyId,
                                List.of(SupportIssueStatus.OPEN, SupportIssueStatus.IN_PROGRESS,
                                                SupportIssueStatus.WAITING_FOR_RESPONSE));

                List<PlatformAuditLogResponse> recentEvents = platformAuditLogRepository
                                .findByTargetTypeAndTargetIdOrderByCreatedAtDesc("SOCIETY", String.valueOf(societyId))
                                .stream()
                                .map(PlatformAuditLogResponse::fromEntity)
                                .toList();

                return new SocietyUsageMonitoringResponse(
                                society.getId(),
                                society.getName(),
                                society.getCode(),
                                society.isActive(),
                                totalResidents,
                                totalStaff,
                                totalAdmins,
                                totalParcelsRegistered,
                                parcelsReceivedAtReception,
                                parcelsAssignedToRunners,
                                completedDeliveries,
                                pendingDeliveries,
                                openSupportIssues,
                                recentEvents);
        }

        private PlatformSocietyResponse mapToPlatformSocietyResponse(Society s) {
                long totalUsers = userRepository.countBySocietyId(s.getId());
                long totalResidents = userRepository.countBySocietyIdAndRole(s.getId(), UserRole.RESIDENT);
                long totalStaff = userRepository.countBySocietyIdAndRole(s.getId(), UserRole.ADMIN)
                                + userRepository.countBySocietyIdAndRole(s.getId(), UserRole.RECEPTION)
                                + userRepository.countBySocietyIdAndRole(s.getId(), UserRole.RUNNER);

                Optional<User> adminOpt = userRepository.findBySocietyIdAndRole(s.getId(), UserRole.ADMIN).stream()
                                .findFirst();
                String adminName = adminOpt.map(User::getFullName).orElse(null);
                String adminEmail = adminOpt.map(User::getEmail).orElse(null);
                String adminPhone = adminOpt.map(User::getPhoneNumber).orElse(null);
                String adminStaffLoginId = adminOpt.map(User::getStaffLoginId).orElse(null);
                String adminStatus = adminOpt.map(u -> u.isMustChangePassword() ? "PASSWORD_CHANGE_REQUIRED"
                                : (u.isActive() ? "ACTIVE" : "INACTIVE")).orElse("NONE");

                return new PlatformSocietyResponse(
                                s.getId(),
                                s.getName(),
                                s.getCode(),
                                s.getAddress(),
                                s.getCity(),
                                s.getState(),
                                s.getPincode(),
                                s.isActive(),
                                s.getSuspendedAt(),
                                s.getSuspensionReason(),
                                s.getCreatedAt(),
                                totalUsers,
                                totalResidents,
                                totalStaff,
                                s.getStatus(),
                                s.getRejectionReason(),
                                s.getRejectedAt(),
                                s.getApprovedAt(),
                                adminName,
                                adminEmail,
                                adminPhone,
                                adminStaffLoginId,
                                adminStatus);
        }

        private String generateUniqueSocietyCode(String name) {
                String base = name.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
                if (base.length() > 6) {
                        base = base.substring(0, 6);
                } else if (base.length() < 3) {
                        base = (base + "SOC").substring(0, 3);
                }

                String candidate = base;
                int counter = 1;
                while (societyRepository.existsByCode(candidate)) {
                        candidate = base + counter;
                        counter++;
                }
                return candidate;
        }

        private String generateSecureTemporaryPassword() {
                final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
                final String LOWER = "abcdefghjkmnpqrstuvwxyz";
                final String DIGITS = "23456789";
                final String ALL = UPPER + LOWER + DIGITS;

                SecureRandom random = new SecureRandom();
                StringBuilder sb = new StringBuilder();
                sb.append(UPPER.charAt(random.nextInt(UPPER.length())));
                sb.append(LOWER.charAt(random.nextInt(LOWER.length())));
                sb.append(DIGITS.charAt(random.nextInt(DIGITS.length())));
                for (int i = 0; i < 9; i++) {
                        sb.append(ALL.charAt(random.nextInt(ALL.length())));
                }

                char[] chars = sb.toString().toCharArray();
                for (int i = chars.length - 1; i > 0; i--) {
                        int j = random.nextInt(i + 1);
                        char temp = chars[i];
                        chars[i] = chars[j];
                        chars[j] = temp;
                }
                return new String(chars);
        }
}
