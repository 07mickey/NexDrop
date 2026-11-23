package com.nexdrop.domain.parcel.exception;

import com.nexdrop.exception.NexDropException;

/**
 * Thrown when an invalid status transition or operation is attempted on a parcel.
 */
public class InvalidParcelStateException extends NexDropException {

    public InvalidParcelStateException(String message) {
        super(message);
    }
}

