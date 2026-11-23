package com.nexdrop.domain.delegation.service;

import com.nexdrop.domain.delegation.dto.CourierOtpDelegationResponse;
import com.nexdrop.domain.delegation.dto.DelegateCourierOtpRequest;
import com.nexdrop.domain.delegation.dto.RecoverCourierOtpResponse;
import com.nexdrop.domain.delegation.model.CourierOtpDelegation;
import com.nexdrop.domain.delegation.model.CourierOtpStatus;
import com.nexdrop.domain.delegation.model.OtpAccessLog;
import com.nexdrop.domain.delegation.model.OtpAccessOutcome;
import com.nexdrop.domain.delegation.repository.CourierOtpDelegationRepository;
import com.nexdrop.domain.delegation.repository.OtpAccessLogRepository;
import com.nexdrop.domain.parcel.exception.ParcelNotFoundException;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelHistory;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.security.crypto.AesGcmCryptoService;
import com.nexdrop.security.crypto.EncryptedOtpData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

@Service
public class CourierOtpDelegationService {

    private static final Logger log = LoggerFactory.getLogger(CourierOtpDelegationService.class);

    private final CourierOtpDelegationRepository delegationRepository;
    private final OtpAccessLogRepository accessLogRepository;
    private final ParcelRepository parcelRepository;
    private final UserRepository userRepository;
    private final ParcelHistoryRepository historyRepository;
    private final AesGcmCryptoService cryptoService;

    public CourierOtpDelegationService(
            CourierOtpDelegationRepository delegationRepository,
            OtpAccessLogRepository accessLogRepository,
            ParcelRepository parcelRepository,
            UserRepository userRepository,
            ParcelHistoryRepository historyRepository,
            AesGcmCryptoService cryptoService) {
        this.delegationRepository = delegationRepository;
        this.accessLogRepository = accessLogRepository;
        this.parcelRepository = parcelRepository;
        this.userRepository = userRepository;
        this.historyRepository = historyRepository;
        this.cryptoService = cryptoService;
    }

    @Transactional(readOnly = true)
    public void validateResidentParcelOwnership(Long parcelId, Long societyId, Long residentId) {
        Parcel parcel = parcelRepository.findByIdAndSocietyId(parcelId, societyId)
                .orElseThrow(() -> new ParcelNotFoundException("Parcel not found: " + parcelId));

        if (residentId != null && (parcel.getResident() == null || !parcel.getResident().getId().equals(residentId))) {
            throw new AccessDeniedException("Residents can only authorize shopping delivery OTPs for their own parcels");
        }
    }

    @Transactional(readOnly = true)
    public void validateParcelInSociety(Long parcelId, Long societyId) {
        if (parcelRepository.findByIdAndSocietyId(parcelId, societyId).isEmpty()) {
            throw new ParcelNotFoundException("Parcel not found: " + parcelId);
        }
    }

    /**
     * Resident submits an encrypted shopping delivery OTP for an expected package.
     */
    @Transactional
    public CourierOtpDelegationResponse delegateCourierOtp(
            Long parcelId, Long societyId, Long residentId, DelegateCourierOtpRequest request) {
        Parcel parcel = parcelRepository.findByIdAndSocietyId(parcelId, societyId)
                .orElseThrow(() -> new ParcelNotFoundException("Parcel not found: " + parcelId));

        if (residentId != null && (parcel.getResident() == null || !parcel.getResident().getId().equals(residentId))) {
            throw new AccessDeniedException("Residents can only authorize shopping delivery OTPs for their own parcels");
        }

        // Deactivate any existing active delegation for this parcel to enforce unique active_parcel_id constraint C2
        delegationRepository.findBySocietyIdAndParcelIdAndActiveParcelIdNotNull(societyId, parcelId)
                .ifPresent(existing -> {
                    existing.deactivate(CourierOtpStatus.REVOKED);
                    delegationRepository.saveAndFlush(existing);
                });

        // Encrypt the shopping platform OTP using AES-256-GCM
        EncryptedOtpData encryptedData = cryptoService.encrypt(request.courierOtp().trim());

        CourierOtpDelegation delegation = new CourierOtpDelegation(
                parcel.getSociety(),
                parcel,
                encryptedData.encryptedOtp(),
                encryptedData.initializationVector(),
                encryptedData.authTag(),
                encryptedData.keyVersion()
        );
        delegation.setStatus(CourierOtpStatus.PENDING);
        delegation.activate();

        CourierOtpDelegation saved = delegationRepository.save(delegation);

        String platformName = request.shoppingPlatform() != null && !request.shoppingPlatform().isBlank()
                ? request.shoppingPlatform().trim()
                : (parcel.getCourierPartner() != null ? parcel.getCourierPartner() : "Shopping Website");

        if (request.shoppingPlatform() != null && !request.shoppingPlatform().isBlank()) {
            parcel.setCourierPartner(platformName);
            parcelRepository.save(parcel);
        }

        User residentActor = parcel.getResident();
        if (residentActor == null && residentId != null) {
            residentActor = userRepository.findById(residentId).orElse(null);
        }

        // Record immutable audit history
        if (residentActor != null) {
            ParcelHistory history = new ParcelHistory(
                    parcel.getSociety(),
                    parcel,
                    parcel.getStatus(),
                    parcel.getStatus(),
                    residentActor,
                    UserRole.RESIDENT,
                    "Shopping Delivery OTP authorized for gate reception (" + platformName + ")"
            );
            historyRepository.save(history);
        }

        log.info("Resident delegated shopping delivery OTP for parcel [{}] in society [{}]", parcel.getTrackingNumber(), societyId);

        return new CourierOtpDelegationResponse(
                saved.getId(),
                parcel.getId(),
                societyId,
                saved.getStatus(),
                platformName,
                saved.getFirstAccessedAt(),
                saved.getCreatedAt()
        );
    }

    /**
     * Query delegation status without revealing the plaintext OTP.
     */
    @Transactional(readOnly = true)
    public Optional<CourierOtpDelegationResponse> getDelegationStatus(Long parcelId, Long societyId, Long userId) {
        Parcel parcel = parcelRepository.findByIdAndSocietyId(parcelId, societyId)
                .orElseThrow(() -> new ParcelNotFoundException("Parcel not found: " + parcelId));

        if (userId != null && (parcel.getResident() == null || !parcel.getResident().getId().equals(userId))) {
            throw new AccessDeniedException("Residents can only query shopping delivery OTP status for their own parcels");
        }

        return delegationRepository.findBySocietyIdAndParcelIdOrderByCreatedAtDesc(societyId, parcelId)
                .stream().findFirst()
                .map(d -> new CourierOtpDelegationResponse(
                        d.getId(),
                        parcel.getId(),
                        societyId,
                        d.getStatus(),
                        parcel.getCourierPartner() != null ? parcel.getCourierPartner() : "Shopping Website",
                        d.getFirstAccessedAt(),
                        d.getCreatedAt()
                ));
    }

    /**
     * Reception staff recovers the shopping delivery OTP at the main gate to confirm delivery with courier rider.
     */
    @Transactional
    public RecoverCourierOtpResponse recoverCourierOtp(
            Long parcelId, Long societyId, Long staffId, String idempotencyKey, String terminalDeviceId) {
        Parcel parcel = parcelRepository.findByIdAndSocietyId(parcelId, societyId)
                .orElseThrow(() -> new ParcelNotFoundException("Parcel not found: " + parcelId));

        User staff = userRepository.findByIdAndSocietyId(staffId, societyId)
                .orElseThrow(() -> new AccessDeniedException("Staff member not found in society"));

        if (staff.getRole() != UserRole.RECEPTION && staff.getRole() != UserRole.ADMIN) {
            throw new AccessDeniedException("Only front desk reception or administrators can access courier delivery OTPs");
        }

        String keyHash = hashKey(idempotencyKey != null ? idempotencyKey : ("staff-" + staffId + "-time-" + System.currentTimeMillis()));

        // Check for active delegation
        Optional<CourierOtpDelegation> activeOpt = delegationRepository
                .findBySocietyIdAndParcelIdAndActiveParcelIdNotNull(societyId, parcelId);

        CourierOtpDelegation delegation;
        OtpAccessOutcome outcome;

        if (activeOpt.isPresent()) {
            delegation = activeOpt.get();
            outcome = OtpAccessOutcome.INITIAL_SUCCESS;

            // Decrypt with AES-GCM
            String plainOtp = cryptoService.decrypt(
                    delegation.getEncryptedOtp(),
                    delegation.getInitializationVector(),
                    delegation.getAuthTag()
            );

            // Transition status to ACCESSED and deactivate active_parcel_id
            delegation.setFirstAccessedAt(LocalDateTime.now());
            delegation.setFirstAccessedByStaff(staff);
            delegation.setRecoveryExpiresAt(LocalDateTime.now().plusMinutes(5));
            delegation.deactivate(CourierOtpStatus.ACCESSED);
            delegationRepository.save(delegation);

            // Log access attempt in immutable audit table
            OtpAccessLog accessLog = new OtpAccessLog(
                    parcel.getSociety(),
                    delegation,
                    parcel,
                    staff,
                    keyHash,
                    outcome,
                    terminalDeviceId != null ? terminalDeviceId : "GATE_RECEPTION_TERMINAL"
            );
            accessLogRepository.save(accessLog);

            // Record in parcel history
            String platform = parcel.getCourierPartner() != null ? parcel.getCourierPartner() : "Shopping Website";
            ParcelHistory history = new ParcelHistory(
                    parcel.getSociety(),
                    parcel,
                    parcel.getStatus(),
                    parcel.getStatus(),
                    staff,
                    UserRole.RECEPTION,
                    "Shopping Delivery OTP verified at gate by " + staff.getFullName() + " for courier intake (" + platform + ")"
            );
            historyRepository.save(history);

            log.info("Staff [{}] accessed shopping delivery OTP for parcel [{}]", staff.getFullName(), parcel.getTrackingNumber());

            return new RecoverCourierOtpResponse(
                    parcel.getId(),
                    plainOtp,
                    platform,
                    CourierOtpStatus.ACCESSED,
                    delegation.getFirstAccessedAt(),
                    staff.getFullName()
            );
        } else {
            // Check if recent accessed delegation exists for idempotent retry within 5 minute window
            Optional<CourierOtpDelegation> recentOpt = delegationRepository
                    .findBySocietyIdAndParcelIdOrderByCreatedAtDesc(societyId, parcelId)
                    .stream().findFirst();

            if (recentOpt.isPresent() && recentOpt.get().getStatus() == CourierOtpStatus.ACCESSED) {
                CourierOtpDelegation recent = recentOpt.get();
                LocalDateTime expiry = recent.getRecoveryExpiresAt();
                if (expiry != null && LocalDateTime.now().isBefore(expiry)) {
                    // Allowed idempotent recovery
                    String plainOtp = cryptoService.decrypt(
                            recent.getEncryptedOtp(),
                            recent.getInitializationVector(),
                            recent.getAuthTag()
                    );
                    OtpAccessLog accessLog = new OtpAccessLog(
                            parcel.getSociety(),
                            recent,
                            parcel,
                            staff,
                            keyHash,
                            OtpAccessOutcome.IDEMPOTENT_RETRY,
                            terminalDeviceId != null ? terminalDeviceId : "GATE_RECEPTION_TERMINAL"
                    );
                    accessLogRepository.save(accessLog);

                    return new RecoverCourierOtpResponse(
                            parcel.getId(),
                            plainOtp,
                            parcel.getCourierPartner() != null ? parcel.getCourierPartner() : "Shopping Website",
                            CourierOtpStatus.ACCESSED,
                            recent.getFirstAccessedAt(),
                            staff.getFullName()
                    );
                }
            }

            throw new IllegalStateException("No active or reusable shopping delivery OTP available for this parcel");
        }
    }

    private String hashKey(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
