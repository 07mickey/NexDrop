package com.nexdrop.domain.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "Response containing single-use staff password reset credentials")
public record StaffPasswordResetResponse(
        String staffLoginId,
        String resetCode,
        String resetLink,
        LocalDateTime expiresAt
) {
}
