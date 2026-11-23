package com.nexdrop.domain.delivery.exception;

/**
 * Thrown when attempting to bundle a parcel that already has an active booking.
 * Violates C7 invariant (UNIQUE active_parcel_id).
 */
public class DuplicateActiveParcelBookingException extends RuntimeException {

    public DuplicateActiveParcelBookingException(String message) {
        super(message);
    }

    public DuplicateActiveParcelBookingException(String message, Throwable cause) {
        super(message, cause);
    }
}

