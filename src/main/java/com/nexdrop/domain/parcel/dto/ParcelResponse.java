package com.nexdrop.domain.parcel.dto;

import com.nexdrop.domain.parcel.model.DeliveryRestriction;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Response DTO representing parcel details without exposing JPA entity objects.
 * CRITICAL SECURITY INVARIANT: NEVER exposes plaintext or encrypted OTP.
 */
public record ParcelResponse(
        Long id,
        Long societyId,
        Long unitId,
        String unitNumber,
        Long residentId,
        String residentName,
        String trackingNumber,
        String courierPartner,
        String vendorName,
        String itemDescription,
        DeliveryRestriction deliveryRestriction,
        ParcelStatus status,
        String holdingLocation,
        LocalDate expectedDate,
        LocalDateTime receivedAt,
        LocalDateTime deliveredAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<ParcelPhotoResponse> photos,
        ParcelIntakeResponse latestIntake,
        Boolean isOtpRequired,
        String deliveryInstructions,
        String otpAuthorizationStatus,
        Long activeAuthorizationId,
        String activeStaffName,
        LocalDateTime authorizationExpiresAt,
        Boolean initialRevealConsumed,
        LocalDateTime initialRevealedAt,
        String initialRevealedByStaffName
) {
    /**
     * Backward-compatible 20-arg constructor.
     */
    public ParcelResponse(
            Long id, Long societyId, Long unitId, String unitNumber,
            Long residentId, String residentName, String trackingNumber,
            String courierPartner, String vendorName, String itemDescription,
            DeliveryRestriction deliveryRestriction, ParcelStatus status,
            String holdingLocation, LocalDate expectedDate, LocalDateTime receivedAt,
            LocalDateTime deliveredAt, LocalDateTime createdAt, LocalDateTime updatedAt,
            List<ParcelPhotoResponse> photos, ParcelIntakeResponse latestIntake) {
        this(id, societyId, unitId, unitNumber, residentId, residentName, trackingNumber,
                courierPartner, vendorName, itemDescription, deliveryRestriction, status,
                holdingLocation, expectedDate, receivedAt, deliveredAt, createdAt, updatedAt,
                photos, latestIntake, false, null, "NONE", null, null, null, false, null, null);
    }

    /**
     * Backward-compatible 26-arg constructor.
     */
    public ParcelResponse(
            Long id, Long societyId, Long unitId, String unitNumber,
            Long residentId, String residentName, String trackingNumber,
            String courierPartner, String vendorName, String itemDescription,
            DeliveryRestriction deliveryRestriction, ParcelStatus status,
            String holdingLocation, LocalDate expectedDate, LocalDateTime receivedAt,
            LocalDateTime deliveredAt, LocalDateTime createdAt, LocalDateTime updatedAt,
            List<ParcelPhotoResponse> photos, ParcelIntakeResponse latestIntake,
            Boolean isOtpRequired, String deliveryInstructions, String otpAuthorizationStatus,
            Long activeAuthorizationId, String activeStaffName, LocalDateTime authorizationExpiresAt) {
        this(id, societyId, unitId, unitNumber, residentId, residentName, trackingNumber,
                courierPartner, vendorName, itemDescription, deliveryRestriction, status,
                holdingLocation, expectedDate, receivedAt, deliveredAt, createdAt, updatedAt,
                photos, latestIntake, isOtpRequired, deliveryInstructions, otpAuthorizationStatus,
                activeAuthorizationId, activeStaffName, authorizationExpiresAt, false, null, null);
    }
}
