package com.nexdrop.security.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Request payload to activate a staff account and set password")
public record ActivateAccountRequest(
        @NotBlank(message = "Activation token is required")
        String token,

        String staffLoginId,

        @NotBlank(message = "Password is required")
        @Size(min = 8, message = "Password must be at least 8 characters long")
        String password
) {
    public ActivateAccountRequest(String token, String password) {
        this(token, null, password);
    }
}
