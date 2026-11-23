package com.nexdrop.domain.delivery.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for assigning or reassigning a delivery runner to a booking.
 */
public record AssignRunnerRequest(
        @NotNull(message = "Society ID is required")
        Long societyId,

        @NotNull(message = "Booking ID is required")
        Long bookingId,

        @NotNull(message = "Runner ID is required")
        Long runnerId,

        @NotNull(message = "Assigned-by user ID is required")
        Long assignedByUserId
) {
}

