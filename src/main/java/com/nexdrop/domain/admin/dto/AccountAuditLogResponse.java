package com.nexdrop.domain.admin.dto;

import com.nexdrop.domain.admin.model.AccountAuditLog;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "Audit trail entry for account lifecycle actions")
public record AccountAuditLogResponse(
        Long id,
        Long targetUserId,
        Long actorUserId,
        String action,
        String role,
        String details,
        LocalDateTime createdAt
) {
    public static AccountAuditLogResponse fromEntity(AccountAuditLog log) {
        return new AccountAuditLogResponse(
                log.getId(),
                log.getTargetUserId(),
                log.getActorUserId(),
                log.getAction(),
                log.getRole(),
                log.getDetails(),
                log.getCreatedAt()
        );
    }
}
