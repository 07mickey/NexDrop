package com.nexdrop.common;

import java.time.Instant;

/**
 * Response DTO for the system health check endpoint.
 */
public record HealthResponse(
    String status,
    String application,
    String version,
    Instant timestamp
) {
    public static HealthResponse up(String application, String version) {
        return new HealthResponse("UP", application, version, Instant.now());
    }
}

