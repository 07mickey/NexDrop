package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.BookingType;
import com.nexdrop.domain.delivery.model.DeliveryBooking;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Detailed response representation of a delivery booking.
 */
public record DeliveryBookingResponse(
        Long id,
        Long societyId,
        Long unitId,
        String unitNumber,
        Long residentId,
        String residentName,
        BookingType bookingType,
        BookingStatus status,
        Long slotId,
        LocalDate slotDate,
        LocalTime startTime,
        LocalTime endTime,
        String deliveryNotes,
        LocalDateTime dispatchedAt,
        LocalDateTime completedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<BookingParcelDto> bundledParcels,
        String initialHandoverOtp
) {
    public static DeliveryBookingResponse fromEntity(DeliveryBooking booking, List<BookingParcelDto> parcels, String initialOtp) {
        if (booking == null) {
            return null;
        }
        return new DeliveryBookingResponse(
                booking.getId(),
                booking.getSociety().getId(),
                booking.getUnit().getId(),
                booking.getUnit().getUnitNumber(),
                booking.getResident().getId(),
                booking.getResident().getFullName(),
                booking.getBookingType(),
                booking.getStatus(),
                booking.getSlot() != null ? booking.getSlot().getId() : null,
                booking.getSlot() != null ? booking.getSlot().getSlotDate() : null,
                booking.getSlot() != null ? booking.getSlot().getStartTime() : null,
                booking.getSlot() != null ? booking.getSlot().getEndTime() : null,
                booking.getDeliveryNotes(),
                booking.getDispatchedAt(),
                booking.getCompletedAt(),
                booking.getCreatedAt(),
                booking.getUpdatedAt(),
                parcels != null ? parcels : List.of(),
                initialOtp
        );
    }

    public static DeliveryBookingResponse fromEntity(DeliveryBooking booking, List<BookingParcelDto> parcels) {
        return fromEntity(booking, parcels, null);
    }
}

