package com.nexdrop.domain.platform.dto;

public record SocietyAdminResetResponse(
                Long adminUserId,
                String staffLoginId,
                String adminName,
                String resetCode,
                String resetLink,
                String message) {
}
