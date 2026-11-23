package com.nexdrop.domain.delivery.exception;

/**
 * Thrown when an invalid or incorrect Handover OTP is presented, or when OTP regeneration invariants are violated.
 */
public class InvalidHandoverOtpException extends HandoverOtpException {
    public InvalidHandoverOtpException(String message) {
        super(message);
    }
}

