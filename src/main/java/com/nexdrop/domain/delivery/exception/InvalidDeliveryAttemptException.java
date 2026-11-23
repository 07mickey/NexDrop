package com.nexdrop.domain.delivery.exception;

/**
 * Thrown when delivery attempt recording fails validation (e.g. inactive assignment,
 * runner mismatch violating C8, mismatched society, or invalid parcel outcome).
 */
public class InvalidDeliveryAttemptException extends RuntimeException {

    public InvalidDeliveryAttemptException(String message) {
        super(message);
    }
}

