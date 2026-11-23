package com.nexdrop.domain.notification.sse;

import com.nexdrop.domain.notification.dto.NotificationResponse;
import com.nexdrop.domain.notification.model.NotificationType;

import java.util.Map;

/**
 * Standardized data payload emitted over the Server-Sent Events stream.
 * Minimal and secure: contains identifiers and metadata without exposing confidential secrets or credentials.
 */
public record SseNotificationEvent(
        String eventId,
        String eventName,
        Long notificationId,
        Long societyId,
        Long userId,
        NotificationType notificationType,
        String title,
        String message,
        Long parcelId,
        String parcelTrackingNumber,
        Boolean isRead,
        String createdAt,
        Map<String, Object> metadata
) {
    public static SseNotificationEvent fromNotification(NotificationResponse n, String eventName, Map<String, Object> metadata) {
        return new SseNotificationEvent(
                n.id() != null ? n.id().toString() : "0",
                eventName != null ? eventName : "notification",
                n.id(),
                n.societyId(),
                n.userId(),
                n.notificationType(),
                n.title(),
                n.message(),
                n.parcelId(),
                n.parcelTrackingNumber(),
                n.isRead(),
                n.createdAt() != null ? n.createdAt().toString() : null,
                metadata != null ? metadata : Map.of()
        );
    }
}
