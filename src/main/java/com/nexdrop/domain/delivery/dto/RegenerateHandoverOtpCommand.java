package com.nexdrop.domain.delivery.dto;

import java.time.LocalDateTime;

/**
 * Command to regenerate a Handover OTP, enforcing anti-bypass rules on locked OTPs.
 */
public record RegenerateHandoverOtpCommand(
        Long societyId,
        Long bookingId,
        Long requestedByUserId,
        LocalDateTime expiresAt
) {
    public RegenerateHandoverOtpCommand {
        if (societyId == null) throw new IllegalArgumentException("societyId must not be null");
        if (bookingId == null) throw new IllegalArgumentException("bookingId must not be null");
        if (requestedByUserId == null) throw new IllegalArgumentException("requestedByUserId must not be null");
    }
}

