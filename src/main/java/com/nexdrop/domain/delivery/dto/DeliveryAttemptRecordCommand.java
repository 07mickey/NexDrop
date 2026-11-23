package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.AttemptStatus;
import java.util.List;

/**
 * Immutable command to record a physical doorstep delivery attempt and item-level outcomes.
 */
public record DeliveryAttemptRecordCommand(
        Long societyId,
        Long assignmentId,
        Long bookingId,
        Long runnerId,
        AttemptStatus attemptStatus,
        String runnerNotes,
        List<ParcelOutcomeItem> parcelOutcomes
) {
    public DeliveryAttemptRecordCommand {
        if (societyId == null) {
            throw new IllegalArgumentException("societyId must not be null");
        }
        if (assignmentId == null) {
            throw new IllegalArgumentException("assignmentId must not be null");
        }
        if (bookingId == null) {
            throw new IllegalArgumentException("bookingId must not be null");
        }
        if (runnerId == null) {
            throw new IllegalArgumentException("runnerId must not be null");
        }
        if (attemptStatus == null) {
            throw new IllegalArgumentException("attemptStatus must not be null");
        }
        if (parcelOutcomes == null) {
            parcelOutcomes = List.of();
        }
    }
}

