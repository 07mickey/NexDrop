package com.nexdrop.domain.delivery.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Request payload for verifying a resident's Handover OTP and executing doorstep delivery completion.
 */
public record VerifyOtpAndDeliverRequest(
        @NotNull(message = "Society ID is required")
        Long societyId,

        @NotNull(message = "Assignment ID is required")
        Long assignmentId,

        @NotNull(message = "Booking ID is required")
        Long bookingId,

        @NotNull(message = "Runner ID is required")
        Long runnerId,

        @NotBlank(message = "Handover OTP is required")
        String rawOtp,

        String runnerNotes,

        List<ParcelOutcomeItem> parcelOutcomes
) {
}

