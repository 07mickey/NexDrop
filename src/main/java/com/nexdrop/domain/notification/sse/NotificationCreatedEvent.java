package com.nexdrop.domain.notification.sse;

import com.nexdrop.domain.notification.dto.NotificationResponse;
import com.nexdrop.domain.user.model.UserRole;

import java.util.Map;

/**
 * Spring Application Event dispatched within transactional domain logic.
 * Published to the event bus and consumed ONLY after successful transaction commit.
 */
public record NotificationCreatedEvent(
        NotificationResponse notification,
        Long targetUserId,
        UserRole targetRole,
        String eventName,
        Map<String, Object> metadata
) {
    public static NotificationCreatedEvent forUser(NotificationResponse notification, Long targetUserId, String eventName, Map<String, Object> metadata) {
        return new NotificationCreatedEvent(notification, targetUserId, null, eventName, metadata);
    }

    public static NotificationCreatedEvent forRole(NotificationResponse notification, UserRole targetRole, String eventName, Map<String, Object> metadata) {
        return new NotificationCreatedEvent(notification, null, targetRole, eventName, metadata);
    }
}
