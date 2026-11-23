package com.nexdrop.domain.delivery.exception;

/**
 * Thrown when an idempotency key is reused with a different request payload hash.
 * Maps to HTTP 409 Conflict.
 */
public class MismatchedIdempotencyPayloadException extends RuntimeException {

    public MismatchedIdempotencyPayloadException(String message) {
        super(message);
    }
}

