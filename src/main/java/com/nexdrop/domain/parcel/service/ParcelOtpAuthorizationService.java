package com.nexdrop.domain.parcel.service;

import com.nexdrop.domain.notification.model.NotificationType;
import com.nexdrop.domain.notification.service.NotificationService;
import com.nexdrop.domain.parcel.dto.*;
import com.nexdrop.domain.parcel.exception.ParcelNotFoundException;
import com.nexdrop.domain.parcel.model.*;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelOtpAuthorizationHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelOtpAuthorizationRepository;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.exception.ResourceNotFoundException;
import com.nexdrop.security.crypto.AesGcmCryptoService;
import com.nexdrop.security.crypto.EncryptedOtpData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class ParcelOtpAuthorizationService {

    private static final Logger log = LoggerFactory.getLogger(ParcelOtpAuthorizationService.class);

    private final ParcelRepository parcelRepository;
    private final ParcelOtpAuthorizationRepository authorizationRepository;
    private final ParcelOtpAuthorizationHistoryRepository authorizationHistoryRepository;
    private final ParcelHistoryRepository parcelHistoryRepository;
    private final SocietyRepository societyRepository;
    private final UserRepository userRepository;
    private final ApartmentUnitRepository unitRepository;
    private final AesGcmCryptoService cryptoService;
    private final NotificationService notificationService;

    public ParcelOtpAuthorizationService(
            ParcelRepository parcelRepository,
            ParcelOtpAuthorizationRepository authorizationRepository,
            ParcelOtpAuthorizationHistoryRepository authorizationHistoryRepository,
            ParcelHistoryRepository parcelHistoryRepository,
            SocietyRepository societyRepository,
            UserRepository userRepository,
            ApartmentUnitRepository unitRepository,
            AesGcmCryptoService cryptoService,
            NotificationService notificationService) {
        this.parcelRepository = parcelRepository;
        this.authorizationRepository = authorizationRepository;
        this.authorizationHistoryRepository = authorizationHistoryRepository;
        this.parcelHistoryRepository = parcelHistoryRepository;
        this.societyRepository = societyRepository;
        this.userRepository = userRepository;
        this.unitRepository = unitRepository;
        this.cryptoService = cryptoService;
        this.notificationService = notificationService;
    }

    /**
     * Resident registers an expected parcel with optional delivery OTP and instructions.
     */
    @Transactional
    public ParcelResponse createParcelRequest(Long societyId, Long residentId, CreateParcelRequestDto request) {
        Society society = societyRepository.findById(societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));

        User resident = userRepository.findByIdAndSocietyId(residentId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Resident not found: " + residentId));

        if (resident.getRole() != UserRole.RESIDENT && resident.getRole() != UserRole.ADMIN) {
            throw new AccessDeniedException("Only residents can register parcel requests");
        }

        if (resident.getRole() == UserRole.RESIDENT && !resident.isUnitVerified()) {
            throw new AccessDeniedException("Resident unit ownership is pending verification by society management. Parcel requests are restricted.");
        }

        ApartmentUnit unit = resident.getUnit();
        if (unit == null && request.unitId() != null) {
            unit = unitRepository.findByIdAndSocietyId(request.unitId(), societyId)
                    .orElseThrow(() -> new ResourceNotFoundException("Apartment unit not found: " + request.unitId()));
        }
        if (unit == null) {
            throw new IllegalStateException("Resident does not have an assigned apartment unit");
        }

        String tracking = request.trackingNumber();
        if (tracking == null || tracking.trim().isEmpty()) {
            tracking = "REQ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        }

        Parcel parcel = new Parcel(society, unit, resident, tracking, request.courierPartner());
        parcel.setItemDescription(request.itemDescription());
        parcel.setExpectedDate(request.expectedDate());
        parcel.setDeliveryInstructions(request.deliveryInstructions());
        parcel.setStatus(ParcelStatus.EXPECTED);

        boolean otpRequired = Boolean.TRUE.equals(request.isOtpRequired());
        parcel.setIsOtpRequired(otpRequired);

        if (otpRequired) {
            if (request.otpValue() == null || request.otpValue().trim().isEmpty()) {
                throw new IllegalArgumentException("Delivery OTP value is required when OTP is enabled");
            }
            EncryptedOtpData encrypted = cryptoService.encrypt(request.otpValue().trim());
            parcel.setEncryptedOtp(encrypted.encryptedOtp());
            parcel.setInitializationVector(encrypted.initializationVector());
            parcel.setAuthTag(encrypted.authTag());
            parcel.setKeyVersion(encrypted.keyVersion());
        }

        Parcel saved = parcelRepository.save(parcel);

        // Record parcel lifecycle history
        ParcelHistory history = new ParcelHistory(
                society, saved, null, ParcelStatus.EXPECTED,
                resident, UserRole.RESIDENT,
                "Expected parcel registered by resident " + resident.getFullName() +
                        (otpRequired ? " with protected delivery OTP" : " (no OTP required)")
        );
        parcelHistoryRepository.save(history);

        log.info("Resident [{}] created expected parcel [{}] (OTP required: {})",
                resident.getId(), saved.getTrackingNumber(), otpRequired);

        return toParcelResponse(saved);
    }

    /**
     * Reception staff requests OTP access for a parcel.
     * Enforces that parcel requires OTP, and creates a REQUESTED grant.
     */
    @Transactional
    public OtpAuthorizationResponse requestOtpAccess(
            Long parcelId, Long societyId, Long staffId, RequestOtpAccessRequest request) {
        Parcel parcel = parcelRepository.findByIdAndSocietyId(parcelId, societyId)
                .orElseThrow(() -> new ParcelNotFoundException("Parcel not found: " + parcelId));

        if (!Boolean.TRUE.equals(parcel.getIsOtpRequired())) {
            throw new IllegalStateException("Parcel does not require OTP authorization");
        }

        User staff = userRepository.findByIdAndSocietyId(staffId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found: " + staffId));

        if (staff.getRole() != UserRole.RECEPTION && staff.getRole() != UserRole.ADMIN) {
            throw new AccessDeniedException("Only reception staff can request OTP access");
        }

        // Check if there is already a pending or approved grant for this parcel
        Optional<ParcelOtpAuthorization> existingOpt = authorizationRepository
                .findFirstBySocietyIdAndParcelIdOrderByRequestedAtDesc(societyId, parcelId);

        if (existingOpt.isPresent()) {
            ParcelOtpAuthorization existing = existingOpt.get();
            if (existing.getStatus() == OtpAuthorizationStatus.REQUESTED) {
                // Return existing pending authorization
                return OtpAuthorizationResponse.fromEntity(existing);
            }
            if (existing.getStatus() == OtpAuthorizationStatus.APPROVED && !existing.isExpired()) {
                // Existing approved grant is active and ready to be revealed
                return OtpAuthorizationResponse.fromEntity(existing);
            }
        }

        String notes = request != null ? request.notes() : null;
        ParcelOtpAuthorization auth = new ParcelOtpAuthorization(
                parcel.getSociety(), parcel, parcel.getResident(), staff, notes
        );
        ParcelOtpAuthorization saved = authorizationRepository.save(auth);

        // Append to immutable authorization history
        ParcelOtpAuthorizationHistory authHistory = new ParcelOtpAuthorizationHistory(
                saved, parcel.getSociety(), parcel, null,
                OtpAuthorizationStatus.REQUESTED.name(), staff, staff.getRole().name(),
                "Access requested by " + staff.getFullName() + (notes != null ? ": " + notes : "")
        );
        authorizationHistoryRepository.save(authHistory);

        // Notify resident via NotificationService
        String notifMsg = "Reception staff " + staff.getFullName() + " has requested access to your delivery OTP for parcel " +
                parcel.getTrackingNumber() + " (" + parcel.getCourierPartner() + ").";
        notificationService.createNotification(
                parcel.getSociety(), parcel.getResident(), parcel,
                NotificationType.OTP_ACCESS_REQUESTED,
                "Delivery OTP Access Requested",
                notifMsg,
                Map.of("authorizationId", saved.getId(), "parcelId", parcel.getId())
        );

        log.info("Staff [{}] requested OTP access for parcel [{}] -> Auth ID [{}]",
                staff.getId(), parcel.getId(), saved.getId());

        return OtpAuthorizationResponse.fromEntity(saved);
    }

    /**
     * Resident approves an OTP access request.
     * Generates a single-use grant valid for 15 minutes.
     */
    @Transactional
    public OtpAuthorizationResponse approveOtpAccess(
            Long parcelId, Long authId, Long societyId, Long residentId, RespondOtpAccessRequest request) {
        ParcelOtpAuthorization auth = authorizationRepository.findByIdAndSocietyId(authId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("OTP Authorization not found: " + authId));

        if (!auth.getParcel().getId().equals(parcelId)) {
            throw new IllegalArgumentException("Authorization does not match the specified parcel");
        }

        if (!auth.getResident().getId().equals(residentId)) {
            throw new AccessDeniedException("Only the resident who owns the parcel can approve OTP access");
        }

        if (auth.getStatus() != OtpAuthorizationStatus.REQUESTED) {
            throw new IllegalStateException("Cannot approve authorization in state: " + auth.getStatus());
        }

        LocalDateTime now = LocalDateTime.now();
        auth.setStatus(OtpAuthorizationStatus.APPROVED);
        auth.setRespondedAt(now);
        auth.setExpiresAt(now.plusMinutes(15));
        if (request != null && request.notes() != null) {
            auth.setResidentNotes(request.notes());
        }
        ParcelOtpAuthorization saved = authorizationRepository.save(auth);

        // History audit
        ParcelOtpAuthorizationHistory authHistory = new ParcelOtpAuthorizationHistory(
                saved, auth.getSociety(), auth.getParcel(),
                OtpAuthorizationStatus.REQUESTED.name(), OtpAuthorizationStatus.APPROVED.name(),
                auth.getResident(), UserRole.RESIDENT.name(),
                "Approved by resident " + auth.getResident().getFullName() + " (valid for 15 minutes)"
        );
        authorizationHistoryRepository.save(authHistory);

        // Notify staff member who requested access
        notificationService.createNotification(
                auth.getSociety(), auth.getRequestingStaff(), auth.getParcel(),
                NotificationType.OTP_ACCESS_APPROVED,
                "OTP Access Approved",
                "Resident " + auth.getResident().getFullName() + " approved OTP reveal for parcel " +
                        auth.getParcel().getTrackingNumber() + ". You may reveal it once.",
                Map.of("authorizationId", saved.getId(), "parcelId", auth.getParcel().getId())
        );

        log.info("Resident [{}] approved OTP access [{}] for parcel [{}]",
                residentId, authId, parcelId);

        return OtpAuthorizationResponse.fromEntity(saved);
    }

    /**
     * Resident denies an OTP access request.
     */
    @Transactional
    public OtpAuthorizationResponse denyOtpAccess(
            Long parcelId, Long authId, Long societyId, Long residentId, RespondOtpAccessRequest request) {
        ParcelOtpAuthorization auth = authorizationRepository.findByIdAndSocietyId(authId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("OTP Authorization not found: " + authId));

        if (!auth.getParcel().getId().equals(parcelId)) {
            throw new IllegalArgumentException("Authorization does not match the specified parcel");
        }

        if (!auth.getResident().getId().equals(residentId)) {
            throw new AccessDeniedException("Only the resident who owns the parcel can deny OTP access");
        }

        if (auth.getStatus() != OtpAuthorizationStatus.REQUESTED) {
            throw new IllegalStateException("Cannot deny authorization in state: " + auth.getStatus());
        }

        auth.setStatus(OtpAuthorizationStatus.DENIED);
        auth.setRespondedAt(LocalDateTime.now());
        if (request != null && request.notes() != null) {
            auth.setResidentNotes(request.notes());
        }
        ParcelOtpAuthorization saved = authorizationRepository.save(auth);

        // History audit
        ParcelOtpAuthorizationHistory authHistory = new ParcelOtpAuthorizationHistory(
                saved, auth.getSociety(), auth.getParcel(),
                OtpAuthorizationStatus.REQUESTED.name(), OtpAuthorizationStatus.DENIED.name(),
                auth.getResident(), UserRole.RESIDENT.name(),
                "Denied by resident " + auth.getResident().getFullName()
        );
        authorizationHistoryRepository.save(authHistory);

        // Notify staff
        notificationService.createNotification(
                auth.getSociety(), auth.getRequestingStaff(), auth.getParcel(),
                NotificationType.OTP_ACCESS_DENIED,
                "OTP Access Denied",
                "Resident " + auth.getResident().getFullName() + " denied OTP access for parcel " +
                        auth.getParcel().getTrackingNumber() + ".",
                Map.of("authorizationId", saved.getId(), "parcelId", auth.getParcel().getId())
        );

        log.info("Resident [{}] denied OTP access [{}] for parcel [{}]",
                residentId, authId, parcelId);

        return OtpAuthorizationResponse.fromEntity(saved);
    }

    /**
     * Resident revokes an unused approval before it is consumed.
     */
    @Transactional
    public OtpAuthorizationResponse revokeOtpAccess(Long parcelId, Long authId, Long societyId, Long residentId) {
        ParcelOtpAuthorization auth = authorizationRepository.findByIdAndSocietyId(authId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("OTP Authorization not found: " + authId));

        if (!auth.getParcel().getId().equals(parcelId)) {
            throw new IllegalArgumentException("Authorization does not match the specified parcel");
        }

        if (!auth.getResident().getId().equals(residentId)) {
            throw new AccessDeniedException("Only the resident who owns the parcel can revoke OTP access");
        }

        if (auth.getStatus() != OtpAuthorizationStatus.APPROVED) {
            throw new IllegalStateException("Cannot revoke authorization in state: " + auth.getStatus());
        }

        auth.setStatus(OtpAuthorizationStatus.REVOKED);
        ParcelOtpAuthorization saved = authorizationRepository.save(auth);

        // History audit
        ParcelOtpAuthorizationHistory authHistory = new ParcelOtpAuthorizationHistory(
                saved, auth.getSociety(), auth.getParcel(),
                OtpAuthorizationStatus.APPROVED.name(), OtpAuthorizationStatus.REVOKED.name(),
                auth.getResident(), UserRole.RESIDENT.name(),
                "Revoked by resident " + auth.getResident().getFullName()
        );
        authorizationHistoryRepository.save(authHistory);

        // Notify staff
        notificationService.createNotification(
                auth.getSociety(), auth.getRequestingStaff(), auth.getParcel(),
                NotificationType.OTP_ACCESS_REVOKED,
                "OTP Access Revoked",
                "Resident " + auth.getResident().getFullName() + " revoked OTP access for parcel " +
                        auth.getParcel().getTrackingNumber() + ".",
                Map.of("authorizationId", saved.getId(), "parcelId", auth.getParcel().getId())
        );

        log.info("Resident [{}] revoked OTP access [{}] for parcel [{}]",
                residentId, authId, parcelId);

        return OtpAuthorizationResponse.fromEntity(saved);
    }

    /**
     * Reception staff reveals the delivery OTP.
     * ENFORCES ATOMIC ONE-TIME CONSUMPTION at database level.
     * Concurrent calls will result in exactly 1 success; all others fail safely.
     */
    @Transactional
    public RevealOtpResponse revealOtp(Long parcelId, Long authId, Long societyId, Long staffId) {
        Parcel parcel = parcelRepository.findByIdAndSocietyId(parcelId, societyId)
                .orElseThrow(() -> new ParcelNotFoundException("Parcel not found: " + parcelId));

        if (!Boolean.TRUE.equals(parcel.getIsOtpRequired())) {
            throw new IllegalStateException("Parcel does not have a delivery OTP configured");
        }

        ParcelOtpAuthorization auth = authorizationRepository.findByIdAndSocietyId(authId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("OTP Authorization not found: " + authId));

        if (!auth.getParcel().getId().equals(parcelId)) {
            throw new IllegalArgumentException("Authorization does not match the specified parcel");
        }

        User staff = userRepository.findByIdAndSocietyId(staffId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found: " + staffId));

        if (staff.getRole() != UserRole.RECEPTION) {
            throw new AccessDeniedException("Only reception staff can reveal delivery OTPs");
        }

        // Must match the staff member who was authorized (strictly non-transferable)
        if (!auth.getRequestingStaff().getId().equals(staffId)) {
            throw new AccessDeniedException("OTP access was granted to another receptionist (" +
                    auth.getRequestingStaff().getFullName() + "). Please request your own authorization.");
        }

        if (auth.getStatus() == OtpAuthorizationStatus.CONSUMED) {
            throw new IllegalStateException("OTP authorization has already been consumed. A new authorization request is required.");
        }

        if (auth.getStatus() != OtpAuthorizationStatus.APPROVED) {
            throw new IllegalStateException("Cannot reveal OTP: Authorization is in state " + auth.getStatus());
        }

        if (auth.getExpiresAt() == null || auth.isExpired()) {
            auth.setStatus(OtpAuthorizationStatus.EXPIRED);
            authorizationRepository.save(auth);
            throw new IllegalStateException("OTP authorization has expired. Please request access again.");
        }

        if (parcel.getEncryptedOtp() == null || parcel.getInitializationVector() == null || parcel.getAuthTag() == null) {
            throw new IllegalStateException("Parcel delivery OTP encryption data is missing or corrupted");
        }

        LocalDateTime now = LocalDateTime.now();

        // ATOMIC CONDITIONAL DATABASE UPDATE:
        // Ensures only one thread can transition APPROVED -> CONSUMED
        int rowsUpdated = authorizationRepository.consumeAuthorizationAtomically(
                authId, societyId, auth.getRequestingStaff().getId(),
                OtpAuthorizationStatus.APPROVED, OtpAuthorizationStatus.CONSUMED, now
        );

        if (rowsUpdated == 0) {
            throw new IllegalStateException("Concurrent or invalid reveal attempt. Authorization could not be consumed.");
        }

        // Decrypt OTP using authenticated AES-256-GCM
        String plainOtp = cryptoService.decrypt(
                parcel.getEncryptedOtp(),
                parcel.getInitializationVector(),
                parcel.getAuthTag()
        );

        // Record immutable audit history
        ParcelOtpAuthorizationHistory authHistory = new ParcelOtpAuthorizationHistory(
                auth, parcel.getSociety(), parcel,
                OtpAuthorizationStatus.APPROVED.name(), OtpAuthorizationStatus.CONSUMED.name(),
                staff, staff.getRole().name(),
                "OTP revealed at gate by " + staff.getFullName() + ". Single-use grant consumed."
        );
        authorizationHistoryRepository.save(authHistory);

        // Notify resident that OTP was revealed
        notificationService.createNotification(
                parcel.getSociety(), parcel.getResident(), parcel,
                NotificationType.OTP_ACCESS_CONSUMED,
                "Delivery OTP Revealed",
                "Reception staff " + staff.getFullName() + " has revealed your delivery OTP for parcel " +
                        parcel.getTrackingNumber() + ". The authorization has been consumed.",
                Map.of("authorizationId", authId, "parcelId", parcel.getId())
        );

        log.info("Staff [{}] revealed delivery OTP for parcel [{}] (Auth ID: [{}])",
                staff.getId(), parcel.getId(), authId);

        return new RevealOtpResponse(
                parcel.getId(),
                parcel.getTrackingNumber(),
                parcel.getCourierPartner(),
                plainOtp,
                now,
                staff.getFullName()
        );
    }

    /**
     * Reception staff reveals the delivery OTP for the FIRST time.
     * The first reveal is immediately available to authenticated staff without an initial access request or resident approval.
     * Atomically consumes the parcel's initial reveal entitlement at the database level.
     * Subsequent reveal attempts will fail and require resident-approved authorization.
     */
    @Transactional
    public RevealOtpResponse revealInitialOtp(Long parcelId, Long societyId, Long staffId) {
        Parcel parcel = parcelRepository.findByIdAndSocietyId(parcelId, societyId)
                .orElseThrow(() -> new ParcelNotFoundException("Parcel not found: " + parcelId));

        if (!Boolean.TRUE.equals(parcel.getIsOtpRequired())) {
            throw new IllegalStateException("Parcel does not have a delivery OTP configured");
        }

        User staff = userRepository.findByIdAndSocietyId(staffId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found: " + staffId));

        if (staff.getRole() != UserRole.RECEPTION) {
            throw new AccessDeniedException("Only reception staff can reveal delivery OTPs");
        }

        if (Boolean.TRUE.equals(parcel.getInitialRevealConsumed())) {
            throw new IllegalStateException("Initial OTP reveal entitlement has already been consumed. Please submit an access request to the resident.");
        }

        if (parcel.getEncryptedOtp() == null || parcel.getInitializationVector() == null || parcel.getAuthTag() == null) {
            throw new IllegalStateException("Parcel delivery OTP encryption data is missing or corrupted");
        }

        LocalDateTime now = LocalDateTime.now();

        // ATOMIC CONDITIONAL UPDATE:
        // Guarantees only one concurrent thread can consume the initial reveal entitlement.
        int rowsUpdated = parcelRepository.consumeInitialRevealAtomically(parcelId, societyId, staff, now);

        if (rowsUpdated == 0) {
            throw new IllegalStateException("Concurrent reveal attempt or initial entitlement already consumed.");
        }

        // Decrypt OTP using authenticated AES-256-GCM
        String plainOtp = cryptoService.decrypt(
                parcel.getEncryptedOtp(),
                parcel.getInitializationVector(),
                parcel.getAuthTag()
        );

        // Record parcel custody history
        ParcelHistory history = new ParcelHistory(
                parcel.getSociety(), parcel, parcel.getStatus(), parcel.getStatus(),
                staff, staff.getRole(),
                "Initial delivery OTP viewed at front desk by " + staff.getFullName() + ". Initial reveal entitlement consumed."
        );
        parcelHistoryRepository.save(history);

        // Resident notification: "Reception staff [staff name] viewed your delivery OTP at [timestamp]."
        String formattedTime = now.format(java.time.format.DateTimeFormatter.ofPattern("hh:mm a, dd MMM yyyy"));
        String notifMsg = "Reception staff " + staff.getFullName() + " viewed your delivery OTP at " + formattedTime + ".";
        notificationService.createNotification(
                parcel.getSociety(), parcel.getResident(), parcel,
                NotificationType.OTP_ACCESS_CONSUMED,
                "Delivery OTP Viewed",
                notifMsg,
                Map.of("parcelId", parcel.getId(), "type", "INITIAL_REVEAL")
        );

        log.info("Staff [{}] viewed initial delivery OTP for parcel [{}] at [{}]",
                staff.getId(), parcel.getId(), now);

        return new RevealOtpResponse(
                parcel.getId(),
                parcel.getTrackingNumber(),
                parcel.getCourierPartner(),
                plainOtp,
                now,
                staff.getFullName()
        );
    }

    /**
     * Lists all authorization records for a parcel.
     */
    @Transactional(readOnly = true)
    public List<OtpAuthorizationResponse> getParcelAuthorizations(
            Long parcelId, Long societyId, Long userId, UserRole role) {
        Parcel parcel = parcelRepository.findByIdAndSocietyId(parcelId, societyId)
                .orElseThrow(() -> new ParcelNotFoundException("Parcel not found: " + parcelId));

        if (role == UserRole.RESIDENT && !parcel.getResident().getId().equals(userId)) {
            throw new AccessDeniedException("Residents can only view authorizations for their own parcels");
        }

        return authorizationRepository.findBySocietyIdAndParcelIdOrderByRequestedAtDesc(societyId, parcelId)
                .stream()
                .map(OtpAuthorizationResponse::fromEntity)
                .toList();
    }

    /**
     * Lists authorizations for the resident across all their parcels.
     */
    @Transactional(readOnly = true)
    public List<OtpAuthorizationResponse> getResidentAuthorizations(Long societyId, Long residentId) {
        return authorizationRepository.findBySocietyIdAndResidentIdOrderByRequestedAtDesc(societyId, residentId)
                .stream()
                .map(OtpAuthorizationResponse::fromEntity)
                .toList();
    }

    /**
     * Helper to map Parcel to ParcelResponse with current OTP authorization metadata.
     */
    public ParcelResponse toParcelResponse(Parcel parcel) {
        String authStatus = "NONE";
        Long activeAuthId = null;
        String activeStaffName = null;
        LocalDateTime authExpiresAt = null;

        if (Boolean.TRUE.equals(parcel.getIsOtpRequired())) {
            if (!Boolean.TRUE.equals(parcel.getInitialRevealConsumed())) {
                authStatus = "INITIAL_AVAILABLE";
            } else {
                Optional<ParcelOtpAuthorization> latestAuthOpt = authorizationRepository
                        .findFirstBySocietyIdAndParcelIdOrderByRequestedAtDesc(
                                parcel.getSociety().getId(), parcel.getId()
                        );
                if (latestAuthOpt.isPresent()) {
                    ParcelOtpAuthorization latest = latestAuthOpt.get();
                    authStatus = latest.getStatus().name();
                    activeAuthId = latest.getId();
                    if (latest.getRequestingStaff() != null) {
                        activeStaffName = latest.getRequestingStaff().getFullName();
                    }
                    authExpiresAt = latest.getExpiresAt();
                } else {
                    authStatus = "INITIAL_CONSUMED";
                }
            }
        }

        String initialStaffName = parcel.getInitialRevealedByStaff() != null
                ? parcel.getInitialRevealedByStaff().getFullName() : null;

        return new ParcelResponse(
                parcel.getId(),
                parcel.getSociety().getId(),
                parcel.getUnit().getId(),
                parcel.getUnit().getUnitNumber(),
                parcel.getResident().getId(),
                parcel.getResident().getFullName(),
                parcel.getTrackingNumber(),
                parcel.getCourierPartner(),
                parcel.getVendorName(),
                parcel.getItemDescription(),
                parcel.getDeliveryRestriction(),
                parcel.getStatus(),
                parcel.getHoldingLocation(),
                parcel.getExpectedDate(),
                parcel.getReceivedAt(),
                parcel.getDeliveredAt(),
                parcel.getCreatedAt(),
                parcel.getUpdatedAt(),
                List.of(),
                null,
                parcel.getIsOtpRequired(),
                parcel.getDeliveryInstructions(),
                authStatus,
                activeAuthId,
                activeStaffName,
                authExpiresAt,
                parcel.getInitialRevealConsumed(),
                parcel.getInitialRevealedAt(),
                initialStaffName
        );
    }
}
