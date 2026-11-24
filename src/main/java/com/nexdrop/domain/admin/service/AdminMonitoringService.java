package com.nexdrop.domain.admin.service;

import com.nexdrop.domain.admin.dto.AdminDashboardStatsResponse;
import com.nexdrop.domain.admin.dto.CreateStaffRequest;
import com.nexdrop.domain.admin.dto.StaffUserResponse;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.parcel.dto.ParcelHistoryResponse;
import com.nexdrop.domain.parcel.dto.ParcelResponse;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelHistory;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.exception.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Service managing society-level administrative oversight, analytics aggregation,
 * and staff account management.
 * Strictly enforces that administrative operations NEVER reveal raw parcel OTPs.
 */
@Service
public class AdminMonitoringService {

    private final SocietyRepository societyRepository;
    private final UserRepository userRepository;
    private final ParcelRepository parcelRepository;
    private final DeliveryBookingRepository deliveryBookingRepository;
    private final ParcelHistoryRepository parcelHistoryRepository;
    private final PasswordEncoder passwordEncoder;
    private final com.nexdrop.domain.admin.repository.StaffInvitationRepository staffInvitationRepository;
    private final com.nexdrop.domain.admin.repository.AccountAuditLogRepository accountAuditLogRepository;
    private final AccountAuditService accountAuditService;

    public AdminMonitoringService(
            SocietyRepository societyRepository,
            UserRepository userRepository,
            ParcelRepository parcelRepository,
            DeliveryBookingRepository deliveryBookingRepository,
            ParcelHistoryRepository parcelHistoryRepository,
            PasswordEncoder passwordEncoder,
            com.nexdrop.domain.admin.repository.StaffInvitationRepository staffInvitationRepository,
            com.nexdrop.domain.admin.repository.AccountAuditLogRepository accountAuditLogRepository,
            AccountAuditService accountAuditService) {
        this.societyRepository = societyRepository;
        this.userRepository = userRepository;
        this.parcelRepository = parcelRepository;
        this.deliveryBookingRepository = deliveryBookingRepository;
        this.parcelHistoryRepository = parcelHistoryRepository;
        this.passwordEncoder = passwordEncoder;
        this.staffInvitationRepository = staffInvitationRepository;
        this.accountAuditLogRepository = accountAuditLogRepository;
        this.accountAuditService = accountAuditService;
    }

    @Transactional(readOnly = true)
    public AdminDashboardStatsResponse getDashboardStats(Long societyId) {
        findSociety(societyId);

        List<Parcel> parcels = parcelRepository.findBySocietyId(societyId);
        long totalParcels = parcels.size();
        long storedParcels = parcels.stream().filter(p -> p.getStatus() == ParcelStatus.RECEIVED_AT_RECEPTION || p.getStatus() == ParcelStatus.READY_FOR_PICKUP || p.getStatus() == ParcelStatus.SCHEDULED_FOR_DELIVERY || p.getStatus() == ParcelStatus.RETURNED_TO_STORAGE).count();
        long outForDelivery = parcels.stream().filter(p -> p.getStatus() == ParcelStatus.OUT_FOR_DELIVERY).count();
        long delivered = parcels.stream().filter(p -> p.getStatus() == ParcelStatus.DELIVERED_TO_DOORSTEP || p.getStatus() == ParcelStatus.COLLECTED_AT_RECEPTION || p.getStatus() == ParcelStatus.DELIVERED_DIRECT_RESIDENT_CONFIRMED).count();

        List<User> runners = userRepository.findBySocietyIdAndRole(societyId, UserRole.RUNNER);
        long activeRunners = runners.stream().filter(User::isActive).count();

        long totalResidents = userRepository.findBySocietyIdAndRole(societyId, UserRole.RESIDENT).size();
        long totalReception = userRepository.findBySocietyIdAndRole(societyId, UserRole.RECEPTION).size();

        long activeDeliveries = deliveryBookingRepository.findBySocietyIdAndStatus(societyId, BookingStatus.DISPATCHED).size()
                + deliveryBookingRepository.findBySocietyIdAndStatus(societyId, BookingStatus.CONFIRMED).size();
        long completedDeliveries = deliveryBookingRepository.findBySocietyIdAndStatus(societyId, BookingStatus.COMPLETED).size();

        return new AdminDashboardStatsResponse(
                totalParcels,
                storedParcels,
                outForDelivery,
                delivered,
                activeRunners,
                totalResidents,
                totalReception,
                activeDeliveries,
                completedDeliveries
        );
    }

    @Transactional(readOnly = true)
    public List<ParcelResponse> listParcels(Long societyId) {
        findSociety(societyId);
        List<Parcel> parcels = parcelRepository.findBySocietyId(societyId);
        return parcels.stream()
                .map(this::mapToParcelResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StaffUserResponse> listStaff(Long societyId) {
        findSociety(societyId);
        List<User> staff = new ArrayList<>();
        staff.addAll(userRepository.findBySocietyIdAndRole(societyId, UserRole.RECEPTION));
        staff.addAll(userRepository.findBySocietyIdAndRole(societyId, UserRole.RUNNER));
        staff.addAll(userRepository.findBySocietyIdAndRole(societyId, UserRole.ADMIN));

        return staff.stream()
                .map(StaffUserResponse::fromEntity)
                .toList();
    }

    @Transactional
    public StaffUserResponse createStaff(Long societyId, CreateStaffRequest request) {
        Society society = findSociety(societyId);

        if (request.role() != UserRole.RECEPTION && request.role() != UserRole.RUNNER) {
            throw new IllegalArgumentException("Admin can only provision RECEPTION or RUNNER staff accounts");
        }

        String phone = request.phoneNumber().trim();
        if (userRepository.existsBySocietyIdAndPhoneNumber(societyId, phone)) {
            throw new IllegalArgumentException("Phone number " + phone + " is already registered in this society");
        }

        String encodedPassword = passwordEncoder.encode(request.password());
        User user = new User(
                society,
                null,
                phone,
                request.email() != null ? request.email().trim() : null,
                encodedPassword,
                request.fullName().trim(),
                request.role()
        );

        User saved = userRepository.save(user);
        return StaffUserResponse.fromEntity(saved);
    }

    @Transactional
    public com.nexdrop.domain.admin.dto.StaffInvitationResponse inviteStaff(
            Long societyId, Long adminUserId, com.nexdrop.domain.admin.dto.InviteStaffRequest request, String clientIp) {
        Society society = findSociety(societyId);
        User adminUser = userRepository.findByIdAndSocietyId(adminUserId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin user not found: " + adminUserId));

        if (request.role() != UserRole.RECEPTION && request.role() != UserRole.RUNNER && request.role() != UserRole.ADMIN) {
            throw new IllegalArgumentException("Staff invitation role must be RECEPTION, RUNNER, or ADMIN");
        }

        String phone = request.phoneNumber().trim();
        String email = request.email().trim();

        if (userRepository.existsBySocietyIdAndPhoneNumber(societyId, phone)) {
            throw new IllegalArgumentException("Phone number " + phone + " is already registered in this society");
        }
        if (userRepository.existsBySocietyIdAndEmail(societyId, email)) {
            throw new IllegalArgumentException("Email " + email + " is already registered in this society");
        }

        // Create inactive staff account with unmatchable placeholder hash until invitation is consumed
        String placeholderPassword = "PENDING_ACTIVATION_" + java.util.UUID.randomUUID();
        User staffUser = new User(
                society,
                null,
                phone,
                email,
                passwordEncoder.encode(placeholderPassword),
                request.fullName().trim(),
                request.role()
        );
        staffUser.setActive(false);
        User savedStaff = userRepository.save(staffUser);

        // Generate 32 bytes cryptographically secure single-use token
        byte[] tokenBytes = new byte[32];
        new java.security.SecureRandom().nextBytes(tokenBytes);
        String rawToken = java.util.HexFormat.of().formatHex(tokenBytes);
        String tokenHash = com.nexdrop.security.auth.AuthService.hashToken(rawToken);

        com.nexdrop.domain.admin.model.StaffInvitation invitation = new com.nexdrop.domain.admin.model.StaffInvitation(
                society,
                savedStaff,
                tokenHash,
                request.role(),
                email,
                request.fullName().trim(),
                phone,
                adminUser,
                java.time.LocalDateTime.now().plusHours(48)
        );
        com.nexdrop.domain.admin.model.StaffInvitation savedInvitation = staffInvitationRepository.save(invitation);

        accountAuditService.recordAction(
                society,
                savedStaff.getId(),
                adminUserId,
                "STAFF_INVITED",
                request.role().name(),
                "Staff invitation created for " + request.fullName() + " (" + email + ")",
                clientIp
        );

        String activationLink = "/activate-account?token=" + rawToken;
        return com.nexdrop.domain.admin.dto.StaffInvitationResponse.fromEntityWithToken(savedInvitation, rawToken, activationLink);
    }

    @Transactional
    public List<com.nexdrop.domain.admin.dto.StaffInvitationResponse> listInvitations(Long societyId) {
        findSociety(societyId);
        List<com.nexdrop.domain.admin.model.StaffInvitation> list = staffInvitationRepository.findBySocietyIdOrderByCreatedAtDesc(societyId);

        // Auto-expire past-due pending invitations
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        for (com.nexdrop.domain.admin.model.StaffInvitation inv : list) {
            if (inv.getStatus() == com.nexdrop.domain.admin.model.InvitationStatus.PENDING && inv.getExpiresAt().isBefore(now)) {
                inv.setStatus(com.nexdrop.domain.admin.model.InvitationStatus.EXPIRED);
                staffInvitationRepository.save(inv);
            }
        }

        return list.stream()
                .map(com.nexdrop.domain.admin.dto.StaffInvitationResponse::fromEntity)
                .toList();
    }

    @Transactional
    public com.nexdrop.domain.admin.dto.StaffInvitationResponse revokeInvitation(
            Long societyId, Long adminUserId, Long invitationId, String clientIp) {
        Society society = findSociety(societyId);
        com.nexdrop.domain.admin.model.StaffInvitation invitation = staffInvitationRepository.findById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff invitation not found: " + invitationId));

        if (!invitation.getSociety().getId().equals(societyId)) {
            throw new AccessDeniedException("Invitation does not belong to your society");
        }

        if (invitation.getStatus() != com.nexdrop.domain.admin.model.InvitationStatus.PENDING) {
            throw new IllegalStateException("Only pending invitations can be revoked. Current status: " + invitation.getStatus());
        }

        invitation.setStatus(com.nexdrop.domain.admin.model.InvitationStatus.REVOKED);
        invitation.setRevokedAt(java.time.LocalDateTime.now());
        com.nexdrop.domain.admin.model.StaffInvitation saved = staffInvitationRepository.save(invitation);

        // Deactivate associated pending user
        User staffUser = invitation.getUser();
        staffUser.setActive(false);
        userRepository.save(staffUser);

        accountAuditService.recordAction(
                society,
                staffUser.getId(),
                adminUserId,
                "INVITATION_REVOKED",
                invitation.getRole().name(),
                "Revoked invitation for " + invitation.getFullName(),
                clientIp
        );

        return com.nexdrop.domain.admin.dto.StaffInvitationResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public List<com.nexdrop.domain.admin.dto.AccountAuditLogResponse> listStaffActivity(Long societyId) {
        findSociety(societyId);
        return accountAuditLogRepository.findTop50BySocietyIdOrderByCreatedAtDesc(societyId).stream()
                .map(com.nexdrop.domain.admin.dto.AccountAuditLogResponse::fromEntity)
                .toList();
    }

    @Transactional
    public StaffUserResponse toggleStaffStatus(Long societyId, Long adminUserId, Long staffUserId, String clientIp) {
        Society society = findSociety(societyId);
        User user = userRepository.findByIdAndSocietyId(staffUserId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff user not found: " + staffUserId));

        if (user.getRole() == UserRole.RESIDENT) {
            throw new IllegalArgumentException("Target user is not a staff member");
        }

        user.setActive(!user.isActive());
        User saved = userRepository.save(user);

        accountAuditService.recordAction(
                society,
                saved.getId(),
                adminUserId,
                "STAFF_STATUS_TOGGLED",
                saved.getRole().name(),
                "Staff member " + saved.getFullName() + " status set to " + (saved.isActive() ? "ACTIVE" : "INACTIVE"),
                clientIp
        );

        return StaffUserResponse.fromEntity(saved);
    }

    @Transactional
    public StaffUserResponse toggleStaffStatus(Long societyId, Long staffUserId) {
        return toggleStaffStatus(societyId, null, staffUserId, "127.0.0.1");
    }

    private Society findSociety(Long societyId) {
        return societyRepository.findById(societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));
    }

    private ParcelResponse mapToParcelResponse(Parcel p) {
        return new ParcelResponse(
                p.getId(),
                p.getSociety().getId(),
                p.getUnit().getId(),
                p.getUnit().getUnitNumber(),
                p.getResident().getId(),
                p.getResident().getFullName(),
                p.getTrackingNumber(),
                p.getCourierPartner(),
                p.getVendorName(),
                p.getItemDescription(),
                p.getDeliveryRestriction(),
                p.getStatus(),
                p.getHoldingLocation(),
                p.getExpectedDate(),
                p.getReceivedAt(),
                p.getDeliveredAt(),
                p.getCreatedAt(),
                p.getUpdatedAt(),
                List.of(),
                null // Raw OTP is strictly NULL for admin
        );
    }
}
