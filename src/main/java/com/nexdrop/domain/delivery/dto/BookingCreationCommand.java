package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.BookingType;
import java.util.List;

/**
 * Immutable command representing a resident's delivery booking request.
 */
public record BookingCreationCommand(
        Long societyId,
        Long residentId,
        Long unitId,
        BookingType bookingType,
        Long slotId,
        List<Long> parcelIds,
        String idempotencyKeyHash,
        String requestPayloadHash,
        String deliveryNotes
) {
    public BookingCreationCommand {
        if (societyId == null) {
            throw new IllegalArgumentException("societyId must not be null");
        }
        if (residentId == null) {
            throw new IllegalArgumentException("residentId must not be null");
        }
        if (unitId == null) {
            throw new IllegalArgumentException("unitId must not be null");
        }
        if (bookingType == null) {
            bookingType = BookingType.DOORSTEP_DELIVERY;
        }
        if (parcelIds == null || parcelIds.isEmpty()) {
            throw new IllegalArgumentException("parcelIds must not be empty");
        }
        if (idempotencyKeyHash == null || idempotencyKeyHash.isBlank()) {
            throw new IllegalArgumentException("idempotencyKeyHash must not be blank");
        }
        if (requestPayloadHash == null || requestPayloadHash.isBlank()) {
            throw new IllegalArgumentException("requestPayloadHash must not be blank");
        }
    }
}

