package com.nexdrop.common;

import java.time.Instant;
import java.util.List;

/**
 * Standardized error response structure across NexDrop APIs.
 * Complies with RFC 7807 Problem Details concepts.
 */
public record ErrorResponse(
    int status,
    String error,
    String message,
    String path,
    Instant timestamp,
    List<String> validationErrors
) {
    public ErrorResponse(int status, String error, String message, String path) {
        this(status, error, message, path, Instant.now(), List.of());
    }

    public ErrorResponse(int status, String error, String message, String path, List<String> validationErrors) {
        this(status, error, message, path, Instant.now(), validationErrors);
    }
}

