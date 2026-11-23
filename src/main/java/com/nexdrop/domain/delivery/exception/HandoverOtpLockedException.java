package com.nexdrop.domain.delivery.exception;

/**
 * Thrown when an attempt is made against a locked Handover OTP or when the 3-attempt limit is breached.
 */
public class HandoverOtpLockedException extends HandoverOtpException {
    public HandoverOtpLockedException(String message) {
        super(message);
    }
}

