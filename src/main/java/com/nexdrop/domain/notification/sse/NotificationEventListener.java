package com.nexdrop.domain.notification.sse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Transaction-aware listener for NotificationCreatedEvent.
 * Guarantees that SSE notifications are delivered to client connections ONLY AFTER
 * the enclosing database transaction has successfully committed to MySQL.
 *
 * If a transaction rolls back, no client-visible SSE event is dispatched.
 */
@Component
public class NotificationEventListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

    private final SseConnectionManager sseConnectionManager;

    public NotificationEventListener(SseConnectionManager sseConnectionManager) {
        this.sseConnectionManager = sseConnectionManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNotificationCreated(NotificationCreatedEvent event) {
        try {
            SseNotificationEvent sseEvent = SseNotificationEvent.fromNotification(
                    event.notification(),
                    event.eventName(),
                    event.metadata()
            );

            Long societyId = event.notification().societyId();

            if (event.targetUserId() != null) {
                sseConnectionManager.sendToUser(societyId, event.targetUserId(), sseEvent);
            }

            if (event.targetRole() != null) {
                sseConnectionManager.broadcastToRole(societyId, event.targetRole(), sseEvent);
            }

            log.debug("Published committed SSE event [{}] to recipient(s)", sseEvent.eventId());
        } catch (Exception e) {
            log.error("Failed to broadcast SSE event after transaction commit: {}", e.getMessage(), e);
        }
    }
}
