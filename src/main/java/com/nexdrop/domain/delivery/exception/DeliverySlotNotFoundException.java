package com.nexdrop.domain.delivery.exception;

import com.nexdrop.exception.ResourceNotFoundException;

/**
 * Thrown when a requested delivery slot cannot be found within the society boundary.
 */
public class DeliverySlotNotFoundException extends ResourceNotFoundException {

    public DeliverySlotNotFoundException(String message) {
        super(message);
    }
}

