package com.nexdrop.exception;

/**
 * Thrown when a requested domain resource (parcel, user, unit, slot) is not found.
 */
public class ResourceNotFoundException extends NexDropException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}

