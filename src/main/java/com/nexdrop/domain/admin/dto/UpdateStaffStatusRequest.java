package com.nexdrop.domain.admin.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request payload for explicit, idempotent staff activation / deactivation.
 */
public record UpdateStaffStatusRequest(
        @NotNull(message = "Active status is required")
        Boolean active
) {}
