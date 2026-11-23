package com.nexdrop.domain.parcel.exception;

import com.nexdrop.exception.ResourceNotFoundException;

/**
 * Thrown when a requested Parcel cannot be found within the given society or tenant scope.
 */
public class ParcelNotFoundException extends ResourceNotFoundException {

    public ParcelNotFoundException(String message) {
        super(message);
    }
}

