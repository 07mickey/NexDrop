package com.nexdrop.domain.delivery.exception;

/**
 * Thrown when attempting to book a delivery slot whose capacity limit has already been reached.
 */
public class SlotCapacityExceededException extends RuntimeException {

    public SlotCapacityExceededException(String message) {
        super(message);
    }
}

