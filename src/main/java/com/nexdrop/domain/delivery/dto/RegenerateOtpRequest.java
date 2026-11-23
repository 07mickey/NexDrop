package com.nexdrop.domain.delivery.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

/**
 * Request payload for regenerating a resident's Handover OTP.
 */
public record RegenerateOtpRequest(
        @NotNull(message = "Society ID is required")
        Long societyId,

        @NotNull(message = "Requested-by user ID is required")
        Long requestedByUserId,

        LocalDateTime expiresAt
) {
}

