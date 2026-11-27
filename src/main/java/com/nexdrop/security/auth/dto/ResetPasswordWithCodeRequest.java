package com.nexdrop.security.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Request payload to reset staff password using Admin-provided reset code")
public record ResetPasswordWithCodeRequest(
        @NotBlank(message = "Staff Login ID is required")
        String staffLoginId,

        @NotBlank(message = "Reset code is required")
        String resetCode,

        @NotBlank(message = "New password is required")
        @Size(min = 8, message = "New password must be at least 8 characters long")
        String newPassword
) {
}
