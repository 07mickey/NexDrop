package com.nexdrop.domain.delivery.dto;

import java.time.LocalDateTime;

/**
 * Result of generating or regenerating a resident Handover OTP.
 * Carries the plaintext OTP strictly for one-time transmission to the resident.
 */
public record HandoverOtpGenerationResult(
        Long otpId,
        Long bookingId,
        String rawOtp,
        LocalDateTime expiresAt
) {
    public HandoverOtpGenerationResult {
        if (otpId == null) throw new IllegalArgumentException("otpId must not be null");
        if (bookingId == null) throw new IllegalArgumentException("bookingId must not be null");
        if (rawOtp == null || rawOtp.isBlank()) throw new IllegalArgumentException("rawOtp must not be null or blank");
    }

    @Override
    public String toString() {
        return "HandoverOtpGenerationResult{" +
                "otpId=" + otpId +
                ", bookingId=" + bookingId +
                ", rawOtp=[REDACTED]" +
                ", expiresAt=" + expiresAt +
                '}';
    }
}

