package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.DeliverySlot;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Response representing a delivery slot and its real-time capacity status.
 */
public record DeliverySlotResponse(
        Long id,
        Long societyId,
        LocalDate slotDate,
        LocalTime startTime,
        LocalTime endTime,
        int capacityLimit,
        int bookedCount,
        int remainingCapacity,
        boolean isAvailable
) {
    public static DeliverySlotResponse fromEntity(DeliverySlot slot) {
        if (slot == null) {
            return null;
        }
        int remaining = Math.max(0, slot.getCapacityLimit() - slot.getBookedCount());
        boolean available = Boolean.TRUE.equals(slot.getIsActive()) && remaining > 0;
        return new DeliverySlotResponse(
                slot.getId(),
                slot.getSociety().getId(),
                slot.getSlotDate(),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getCapacityLimit(),
                slot.getBookedCount(),
                remaining,
                available
        );
    }
}

