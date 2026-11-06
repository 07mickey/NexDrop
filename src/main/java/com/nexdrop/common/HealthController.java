package com.nexdrop.common;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Health check controller providing basic service liveness and version telemetry.
 */
@RestController
@RequestMapping("/api/v1/health")
@Tag(name = "System Health", description = "Endpoints for service liveness and operational monitoring")
public class HealthController {

    private final String applicationName;
    private final String applicationVersion;

    public HealthController(
            @Value("${spring.application.name:nexdrop}") String applicationName,
            @Value("${nexdrop.version:0.1.0-SNAPSHOT}") String applicationVersion) {
        this.applicationName = applicationName;
        this.applicationVersion = applicationVersion;
    }

    @GetMapping
    @Operation(summary = "Service Health Check", description = "Returns service liveness status and version metadata")
    public ResponseEntity<HealthResponse> getHealth() {
        return ResponseEntity.ok(HealthResponse.up(applicationName, applicationVersion));
    }
}

