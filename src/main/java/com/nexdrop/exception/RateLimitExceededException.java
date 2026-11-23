package com.nexdrop.exception;

/**
 * Thrown when an incoming request exceeds the configured rate limit or brute-force threshold.
 * Mapped to HTTP 429 Too Many Requests.
 */
public class RateLimitExceededException extends RuntimeException {

    public RateLimitExceededException(String message) {
        super(message);
    }
}

