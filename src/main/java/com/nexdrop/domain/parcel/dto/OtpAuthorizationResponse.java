package com.nexdrop.domain.parcel.dto;

import com.nexdrop.domain.parcel.model.OtpAuthorizationStatus;
import com.nexdrop.domain.parcel.model.ParcelOtpAuthorization;
import java.time.LocalDateTime;

/**
 * Public response DTO for OTP authorization states.
 * CRITICAL SECURITY INVARIANT: NEVER contains plaintext or encrypted OTP.
 */
public record OtpAuthorizationResponse(
        Long id,
        Long societyId,
        Long parcelId,
        String trackingNumber,
        String courierPartner,
        String itemDescription,
        Long residentId,
        String residentName,
        String unitNumber,
        Long staffId,
        String staffName,
        OtpAuthorizationStatus status,
        LocalDateTime requestedAt,
        LocalDateTime respondedAt,
        LocalDateTime consumedAt,
        LocalDateTime expiresAt,
        String staffNotes,
        String residentNotes,
        boolean isExpired
) {
    public static OtpAuthorizationResponse fromEntity(ParcelOtpAuthorization auth) {
        if (auth == null) return null;
        return new OtpAuthorizationResponse(
                auth.getId(),
                auth.getSociety() != null ? auth.getSociety().getId() : null,
                auth.getParcel() != null ? auth.getParcel().getId() : null,
                auth.getParcel() != null ? auth.getParcel().getTrackingNumber() : null,
                auth.getParcel() != null ? auth.getParcel().getCourierPartner() : null,
                auth.getParcel() != null ? auth.getParcel().getItemDescription() : null,
                auth.getResident() != null ? auth.getResident().getId() : null,
                auth.getResident() != null ? auth.getResident().getFullName() : null,
                auth.getParcel() != null && auth.getParcel().getUnit() != null ? auth.getParcel().getUnit().getUnitNumber() : null,
                auth.getRequestingStaff() != null ? auth.getRequestingStaff().getId() : null,
                auth.getRequestingStaff() != null ? auth.getRequestingStaff().getFullName() : null,
                auth.getStatus(),
                auth.getRequestedAt(),
                auth.getRespondedAt(),
                auth.getConsumedAt(),
                auth.getExpiresAt(),
                auth.getStaffNotes(),
                auth.getResidentNotes(),
                auth.isExpired()
        );
    }
}
