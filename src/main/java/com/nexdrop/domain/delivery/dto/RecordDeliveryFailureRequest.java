package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.AttemptStatus;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Request payload for recording a non-handover delivery attempt failure (e.g. resident unavailable or refused).
 */
public record RecordDeliveryFailureRequest(
        @NotNull(message = "Society ID is required")
        Long societyId,

        @NotNull(message = "Assignment ID is required")
        Long assignmentId,

        @NotNull(message = "Booking ID is required")
        Long bookingId,

        @NotNull(message = "Runner ID is required")
        Long runnerId,

        @NotNull(message = "Attempt status is required")
        AttemptStatus attemptStatus,

        String runnerNotes,

        List<ParcelOutcomeItem> parcelOutcomes
) {
}

