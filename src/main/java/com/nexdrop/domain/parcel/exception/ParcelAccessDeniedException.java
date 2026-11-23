package com.nexdrop.domain.parcel.exception;

import com.nexdrop.exception.NexDropException;

/**
 * Thrown when a user attempts to access or manipulate a parcel belonging to another resident or society.
 */
public class ParcelAccessDeniedException extends NexDropException {

    public ParcelAccessDeniedException(String message) {
        super(message);
    }
}

