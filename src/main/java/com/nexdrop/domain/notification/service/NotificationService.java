package com.nexdrop.domain.notification.service;

import com.nexdrop.domain.notification.dto.NotificationResponse;
import com.nexdrop.domain.notification.model.Notification;
import com.nexdrop.domain.notification.model.NotificationType;
import com.nexdrop.domain.notification.repository.NotificationRepository;
import com.nexdrop.domain.notification.sse.NotificationCreatedEvent;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;

    public NotificationService(
            NotificationRepository notificationRepository,
            ApplicationEventPublisher eventPublisher) {
        this.notificationRepository = notificationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public Notification createNotification(
            Society society, User recipient, Parcel parcel,
            NotificationType type, String title, String message) {
        return createNotification(society, recipient, parcel, type, title, message, Map.of());
    }

    @Transactional
    public Notification createNotification(
            Society society, User recipient, Parcel parcel,
            NotificationType type, String title, String message, Map<String, Object> metadata) {
        if (recipient == null) {
            log.warn("Cannot create notification without recipient user");
            return null;
        }

        Notification notification = new Notification(society, recipient, parcel, type, title, message);
        Notification saved = notificationRepository.save(notification);
        log.info("Created notification [{}] type [{}] for user [{}] in society [{}]",
                saved.getId(), type, recipient.getId(), society.getId());

        NotificationResponse response = NotificationResponse.fromEntity(saved);
        eventPublisher.publishEvent(NotificationCreatedEvent.forUser(
                response, recipient.getId(), "notification", metadata != null ? metadata : Map.of()
        ));

        return saved;
    }

    @Transactional
    public void broadcastToRole(
            Society society, UserRole role, Parcel parcel,
            NotificationType type, String title, String message, Map<String, Object> metadata) {
        Long parcelId = parcel != null ? parcel.getId() : null;
        String tracking = parcel != null ? parcel.getTrackingNumber() : null;

        NotificationResponse broadcastResponse = new NotificationResponse(
                System.currentTimeMillis(),
                society.getId(),
                null,
                parcelId,
                tracking,
                type,
                title,
                message,
                false,
                LocalDateTime.now()
        );

        eventPublisher.publishEvent(NotificationCreatedEvent.forRole(
                broadcastResponse, role, "notification", metadata != null ? metadata : Map.of()
        ));

        log.info("Queued role-broadcast event for role [{}] in society [{}]: type [{}]",
                role, society.getId(), type);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getUserNotifications(Long societyId, Long userId) {
        return notificationRepository.findBySocietyIdAndUserIdOrderByCreatedAtDesc(societyId, userId)
                .stream()
                .map(NotificationResponse::fromEntity)
                .toList();
    }

    @Transactional
    public void markNotificationAsRead(Long notificationId, Long societyId, Long userId) {
        Notification notification = notificationRepository.findByIdAndSocietyIdAndUserId(notificationId, societyId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        notification.markAsRead();
        notificationRepository.save(notification);
    }

    @Transactional
    public int markAllAsRead(Long societyId, Long userId) {
        int count = notificationRepository.markAllAsReadBySocietyIdAndUserId(societyId, userId);
        log.info("Marked [{}] notifications as read for user [{}] in society [{}]", count, userId, societyId);
        return count;
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(Long societyId, Long userId) {
        return notificationRepository.countBySocietyIdAndUserIdAndIsReadFalse(societyId, userId);
    }
}
