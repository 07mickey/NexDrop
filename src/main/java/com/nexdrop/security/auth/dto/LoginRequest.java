package com.nexdrop.security.auth.dto;

import com.nexdrop.domain.user.model.UserRole;
import jakarta.validation.constraints.NotBlank;

/**
 * Request payload for user authentication.
 */
public record LoginRequest(
        @NotBlank(message = "Phone number is required")
        String phoneNumber,

        @NotBlank(message = "Password is required")
        String password,

        Long societyId,

        UserRole expectedRole
) {
    public LoginRequest(String phoneNumber, String password, Long societyId) {
        this(phoneNumber, password, societyId, null);
    }
}


