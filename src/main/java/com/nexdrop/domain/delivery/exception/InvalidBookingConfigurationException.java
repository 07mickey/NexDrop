package com.nexdrop.domain.delivery.exception;

/**
 * Thrown when a delivery booking request violates configuration invariants
 * (e.g., DOORSTEP_DELIVERY without a slot, SELF_PICKUP with a slot, or multi-tenant/unit mismatch).
 */
public class InvalidBookingConfigurationException extends RuntimeException {

    public InvalidBookingConfigurationException(String message) {
        super(message);
    }
}

