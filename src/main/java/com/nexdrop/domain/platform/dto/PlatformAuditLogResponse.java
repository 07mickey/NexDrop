package com.nexdrop.domain.platform.dto;

import com.nexdrop.domain.platform.model.PlatformAuditLog;

import java.time.LocalDateTime;

public record PlatformAuditLogResponse(
        Long id,
        String action,
        String targetType,
        String targetId,
        String details,
        Long actorId,
        String actorName,
        String ipAddress,
        LocalDateTime createdAt
) {
    public static PlatformAuditLogResponse fromEntity(PlatformAuditLog log) {
        return new PlatformAuditLogResponse(
                log.getId(),
                log.getAction(),
                log.getTargetType(),
                log.getTargetId(),
                log.getDetails(),
                log.getActor() != null ? log.getActor().getId() : null,
                log.getActor() != null ? log.getActor().getFullName() : "Platform System",
                log.getIpAddress(),
                log.getCreatedAt()
        );
    }
}
