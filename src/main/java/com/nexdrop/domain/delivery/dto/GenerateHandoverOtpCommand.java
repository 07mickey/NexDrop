package com.nexdrop.domain.delivery.dto;

import java.time.LocalDateTime;

/**
 * Command to generate the initial Handover OTP upon booking confirmation.
 */
public record GenerateHandoverOtpCommand(
        Long societyId,
        Long bookingId,
        Long requestedByUserId,
        LocalDateTime expiresAt
) {
    public GenerateHandoverOtpCommand {
        if (societyId == null) throw new IllegalArgumentException("societyId must not be null");
        if (bookingId == null) throw new IllegalArgumentException("bookingId must not be null");
    }
}

