package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.HandoverOtp;
import com.nexdrop.domain.delivery.model.HandoverOtpStatus;

import java.time.LocalDateTime;

/**
 * Response representing status of a resident Handover OTP credential.
 */
public record HandoverOtpResponse(
        Long otpId,
        Long bookingId,
        HandoverOtpStatus status,
        int attemptsCount,
        int maxAttempts,
        LocalDateTime expiresAt,
        LocalDateTime verifiedAt,
        String rawOtp
) {
    public static HandoverOtpResponse fromEntity(HandoverOtp otp, String rawOtp) {
        if (otp == null) {
            return null;
        }
        return new HandoverOtpResponse(
                otp.getId(),
                otp.getBooking().getId(),
                otp.getStatus(),
                otp.getAttemptsCount(),
                otp.getMaxAttempts(),
                otp.getExpiresAt(),
                otp.getVerifiedAt(),
                rawOtp
        );
    }

    public static HandoverOtpResponse fromEntity(HandoverOtp otp) {
        return fromEntity(otp, null);
    }

    public static HandoverOtpResponse fromGenerationResult(HandoverOtpGenerationResult result) {
        if (result == null) {
            return null;
        }
        return new HandoverOtpResponse(
                result.otpId(),
                result.bookingId(),
                HandoverOtpStatus.ACTIVE,
                0,
                3,
                result.expiresAt(),
                null,
                result.rawOtp()
        );
    }
}

