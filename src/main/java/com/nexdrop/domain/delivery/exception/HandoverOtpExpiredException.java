package com.nexdrop.domain.delivery.exception;

/**
 * Thrown when an attempt is made to verify or use an expired Handover OTP.
 */
public class HandoverOtpExpiredException extends HandoverOtpException {
    public HandoverOtpExpiredException(String message) {
        super(message);
    }
}

