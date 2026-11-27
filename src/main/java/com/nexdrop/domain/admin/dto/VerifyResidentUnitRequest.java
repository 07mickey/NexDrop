package com.nexdrop.domain.admin.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for administrator approval or rejection of resident unit ownership.
 */
public record VerifyResidentUnitRequest(
        @NotNull(message = "Verified status is required")
        Boolean verified
) {}
