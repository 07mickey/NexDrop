package com.nexdrop.domain.delivery.exception;

import com.nexdrop.exception.ResourceNotFoundException;

/**
 * Thrown when a requested delivery booking cannot be found within the society boundary.
 */
public class DeliveryBookingNotFoundException extends ResourceNotFoundException {

    public DeliveryBookingNotFoundException(String message) {
        super(message);
    }
}

