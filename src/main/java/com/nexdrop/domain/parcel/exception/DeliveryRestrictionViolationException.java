package com.nexdrop.domain.parcel.exception;

import com.nexdrop.exception.NexDropException;

/**
 * Thrown when an operation violates a parcel's delivery restriction
 * (e.g., reception intake of an OPEN_BOX or CUSTOMER_ONLY parcel).
 */
public class DeliveryRestrictionViolationException extends NexDropException {

    public DeliveryRestrictionViolationException(String message) {
        super(message);
    }
}

