package com.nexdrop.exception;

/**
 * Base runtime exception for all NexDrop business and domain errors.
 */
public class NexDropException extends RuntimeException {

    public NexDropException(String message) {
        super(message);
    }

    public NexDropException(String message, Throwable cause) {
        super(message, cause);
    }
}

