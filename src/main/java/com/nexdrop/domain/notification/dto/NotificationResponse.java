package com.nexdrop.domain.notification.dto;

import com.nexdrop.domain.notification.model.Notification;
import com.nexdrop.domain.notification.model.NotificationType;

import java.time.LocalDateTime;

public record NotificationResponse(
        Long id,
        Long societyId,
        Long userId,
        Long parcelId,
        String parcelTrackingNumber,
        NotificationType notificationType,
        String title,
        String message,
        Boolean isRead,
        LocalDateTime createdAt
) {
    public static NotificationResponse fromEntity(Notification n) {
        Long parcelId = n.getParcel() != null ? n.getParcel().getId() : null;
        String tracking = n.getParcel() != null ? n.getParcel().getTrackingNumber() : null;
        return new NotificationResponse(
                n.getId(),
                n.getSociety().getId(),
                n.getUser().getId(),
                parcelId,
                tracking,
                n.getNotificationType(),
                n.getTitle(),
                n.getMessage(),
                n.getIsRead(),
                n.getCreatedAt()
        );
    }
}
