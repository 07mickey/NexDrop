package com.nexdrop.domain.admin.dto;

import com.nexdrop.domain.user.model.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Payload for provisioning a new staff member (RECEPTION or RUNNER) by an administrator.
 */
public record CreateStaffRequest(
        @NotBlank(message = "Full name is required")
        String fullName,

        @NotBlank(message = "Phone number is required")
        String phoneNumber,

        String email,

        @NotBlank(message = "Password is required")
        String password,

        @NotNull(message = "Role is required")
        UserRole role
) {
}
