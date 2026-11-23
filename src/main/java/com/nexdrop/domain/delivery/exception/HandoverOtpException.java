package com.nexdrop.domain.delivery.exception;

/**
 * Base exception for Handover OTP operations.
 */
public class HandoverOtpException extends RuntimeException {
    public HandoverOtpException(String message) {
        super(message);
    }

    public HandoverOtpException(String message, Throwable cause) {
        super(message, cause);
    }
}

