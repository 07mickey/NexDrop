package com.nexdrop.security.auth.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Request payload for inspecting staff invitation details.
 * Transmitted via POST body to prevent activation tokens from appearing in server access logs or URLs.
 */
public record TokenDetailsRequest(
        @NotBlank(message = "Invitation token is required")
        String token
) {}
