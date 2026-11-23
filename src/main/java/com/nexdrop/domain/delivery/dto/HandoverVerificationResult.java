package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.AttemptStatus;

/**
 * Result returned upon successful server-side verification of a resident Handover OTP.
 */
public record HandoverVerificationResult(
        Long attemptId,
        Long bookingId,
        AttemptStatus attemptStatus,
        String message
) {
    public HandoverVerificationResult {
        if (attemptId == null) throw new IllegalArgumentException("attemptId must not be null");
        if (bookingId == null) throw new IllegalArgumentException("bookingId must not be null");
        if (attemptStatus == null) throw new IllegalArgumentException("attemptStatus must not be null");
    }
}

