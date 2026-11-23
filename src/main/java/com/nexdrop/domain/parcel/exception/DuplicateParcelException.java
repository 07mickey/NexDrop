package com.nexdrop.domain.parcel.exception;

import com.nexdrop.exception.NexDropException;

/**
 * Thrown when an active parcel with the same tracking number and courier already exists in the society.
 */
public class DuplicateParcelException extends NexDropException {

    public DuplicateParcelException(String message) {
        super(message);
    }
}

