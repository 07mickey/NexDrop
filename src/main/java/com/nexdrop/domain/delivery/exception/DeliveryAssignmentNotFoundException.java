package com.nexdrop.domain.delivery.exception;

import com.nexdrop.exception.ResourceNotFoundException;

/**
 * Thrown when a requested delivery assignment cannot be found within the society boundary.
 */
public class DeliveryAssignmentNotFoundException extends ResourceNotFoundException {

    public DeliveryAssignmentNotFoundException(String message) {
        super(message);
    }
}

