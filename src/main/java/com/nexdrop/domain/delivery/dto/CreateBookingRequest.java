package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.BookingType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Request payload for creating a doorstep delivery or self-pickup booking.
 */
public record CreateBookingRequest(
        @NotNull(message = "Society ID is required")
        Long societyId,

        @NotNull(message = "Resident ID is required")
        Long residentId,

        @NotNull(message = "Apartment Unit ID is required")
        Long unitId,

        BookingType bookingType,

        Long slotId,

        @NotEmpty(message = "At least one parcel ID must be provided")
        List<Long> parcelIds,

        String deliveryNotes,

        String idempotencyKey
) {
}

