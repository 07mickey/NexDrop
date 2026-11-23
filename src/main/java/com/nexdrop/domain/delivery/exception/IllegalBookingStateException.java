package com.nexdrop.domain.delivery.exception;

/**
 * Thrown when an operation is requested on a booking whose lifecycle state does not permit it
 * (e.g., cancelling an already cancelled, dispatched, or completed booking).
 */
public class IllegalBookingStateException extends RuntimeException {

    public IllegalBookingStateException(String message) {
        super(message);
    }
}

