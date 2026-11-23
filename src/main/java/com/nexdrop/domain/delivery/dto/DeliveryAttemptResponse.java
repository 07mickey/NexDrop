package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.AttemptStatus;
import com.nexdrop.domain.delivery.model.DeliveryAttempt;

import java.time.LocalDateTime;

/**
 * Response representing a recorded delivery visit attempt.
 */
public record DeliveryAttemptResponse(
        Long id,
        Long societyId,
        Long bookingId,
        Long assignmentId,
        Long runnerId,
        int attemptNumber,
        AttemptStatus attemptStatus,
        String runnerNotes,
        LocalDateTime attemptTimestamp
) {
    public static DeliveryAttemptResponse fromEntity(DeliveryAttempt attempt) {
        if (attempt == null) {
            return null;
        }
        return new DeliveryAttemptResponse(
                attempt.getId(),
                attempt.getSociety().getId(),
                attempt.getBooking().getId(),
                attempt.getAssignment().getId(),
                attempt.getRunner().getId(),
                attempt.getAttemptNumber(),
                attempt.getAttemptStatus(),
                attempt.getRunnerNotes(),
                attempt.getAttemptTimestamp()
        );
    }
}

