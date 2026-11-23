package com.nexdrop.domain.delivery.dto;

/**
 * Immutable command to assign a delivery runner to a confirmed doorstep booking.
 */
public record RunnerAssignmentCommand(
        Long societyId,
        Long bookingId,
        Long runnerId,
        Long assignedByUserId
) {
    public RunnerAssignmentCommand {
        if (societyId == null) {
            throw new IllegalArgumentException("societyId must not be null");
        }
        if (bookingId == null) {
            throw new IllegalArgumentException("bookingId must not be null");
        }
        if (runnerId == null) {
            throw new IllegalArgumentException("runnerId must not be null");
        }
        if (assignedByUserId == null) {
            throw new IllegalArgumentException("assignedByUserId must not be null");
        }
    }
}

