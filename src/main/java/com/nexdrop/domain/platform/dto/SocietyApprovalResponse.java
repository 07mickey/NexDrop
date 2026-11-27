package com.nexdrop.domain.platform.dto;

import java.time.LocalDateTime;

public record SocietyApprovalResponse(
        Long requestId,
        Long societyId,
        String societyName,
        String societyCode,
        Long adminUserId,
        String adminLoginId,
        String activationToken,
        String activationLink,
        LocalDateTime expiresAt
) {
}
