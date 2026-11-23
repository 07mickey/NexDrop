package com.nexdrop.domain.notification.sse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.notification.dto.NotificationResponse;
import com.nexdrop.domain.notification.model.Notification;
import com.nexdrop.domain.notification.repository.NotificationRepository;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.security.auth.NexDropPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Centralized in-memory SSE connection manager.
 * Handles emitter registration, multi-tab per user, multi-user per society,
 * heartbeat delivery, timeout cleanup, and Last-Event-ID replay.
 */
@Component
public class SseConnectionManager {

    private static final Logger log = LoggerFactory.getLogger(SseConnectionManager.class);
    private static final long DEFAULT_TIMEOUT_MS = 30 * 60 * 1000L; // 30 minutes
    private static final AtomicLong CONNECTION_COUNTER = new AtomicLong(0);

    private record EmitterKey(Long societyId, Long userId) {}
    private record RoleKey(Long societyId, UserRole role) {}

    public static class ActiveEmitter {
        private final String connectionId;
        private final SseEmitter emitter;
        private final Long societyId;
        private final Long userId;
        private final UserRole role;
        private final long createdAt;

        public ActiveEmitter(String connectionId, SseEmitter emitter, Long societyId, Long userId, UserRole role) {
            this.connectionId = connectionId;
            this.emitter = emitter;
            this.societyId = societyId;
            this.userId = userId;
            this.role = role;
            this.createdAt = System.currentTimeMillis();
        }

        public String getConnectionId() { return connectionId; }
        public SseEmitter getEmitter() { return emitter; }
        public Long getSocietyId() { return societyId; }
        public Long getUserId() { return userId; }
        public UserRole getRole() { return role; }
        public long getCreatedAt() { return createdAt; }
    }

    private final Map<String, ActiveEmitter> allEmitters = new ConcurrentHashMap<>();
    private final Map<EmitterKey, CopyOnWriteArrayList<ActiveEmitter>> userEmitters = new ConcurrentHashMap<>();
    private final Map<RoleKey, CopyOnWriteArrayList<ActiveEmitter>> roleEmitters = new ConcurrentHashMap<>();

    private final NotificationRepository notificationRepository;
    private final ObjectMapper objectMapper;

    public SseConnectionManager(NotificationRepository notificationRepository, ObjectMapper objectMapper) {
        this.notificationRepository = notificationRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Registers a new SSE connection for the authenticated principal.
     * Optionally replays missed notifications if lastEventId is provided.
     *
     * @param principal authenticated principal (with societyId, userId, role)
     * @param lastEventIdStr optional Last-Event-ID header or parameter
     * @return configured SseEmitter
     */
    public SseEmitter register(NexDropPrincipal principal, String lastEventIdStr) {
        Long societyId = principal.societyId();
        Long userId = principal.userId();
        UserRole role = principal.role();

        String connectionId = "conn-" + userId + "-" + CONNECTION_COUNTER.incrementAndGet();
        SseEmitter emitter = new SseEmitter(DEFAULT_TIMEOUT_MS);

        ActiveEmitter active = new ActiveEmitter(connectionId, emitter, societyId, userId, role);

        // Register in indexes
        allEmitters.put(connectionId, active);
        userEmitters.computeIfAbsent(new EmitterKey(societyId, userId), k -> new CopyOnWriteArrayList<>()).add(active);
        roleEmitters.computeIfAbsent(new RoleKey(societyId, role), k -> new CopyOnWriteArrayList<>()).add(active);

        // Clean-up hooks
        Runnable cleanup = () -> removeEmitter(connectionId);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());

        log.info("SSE connection registered: [{}] for user [{}] role [{}] in society [{}]. Active connections for user: {}",
                connectionId, userId, role, societyId, getUserConnectionCount(societyId, userId));

        // 1. Send initial connected event
        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .id("init-" + connectionId)
                    .data(Map.of(
                            "status", "CONNECTED",
                            "connectionId", connectionId,
                            "userId", userId,
                            "societyId", societyId,
                            "timestamp", System.currentTimeMillis()
                    ), MediaType.APPLICATION_JSON));
        } catch (IOException e) {
            log.warn("Failed to send initial SSE handshake event for connection [{}]: {}", connectionId, e.getMessage());
            removeEmitter(connectionId);
            return emitter;
        }

        // 2. Replay missed notifications if Last-Event-ID is provided
        if (lastEventIdStr != null && !lastEventIdStr.isBlank()) {
            replayMissedNotifications(active, lastEventIdStr.trim());
        }

        return emitter;
    }

    /**
     * Replays missed notifications for this user that were persisted after lastEventId.
     */
    private void replayMissedNotifications(ActiveEmitter active, String lastEventIdStr) {
        try {
            Long lastId = Long.parseLong(lastEventIdStr);
            List<Notification> missed = notificationRepository
                    .findBySocietyIdAndUserIdAndIdGreaterThanOrderByIdAsc(active.getSocietyId(), active.getUserId(), lastId);

            if (!missed.isEmpty()) {
                log.info("Replaying [{}] missed notifications for user [{}] after event ID [{}]",
                        missed.size(), active.getUserId(), lastId);
                for (Notification n : missed) {
                    NotificationResponse resp = NotificationResponse.fromEntity(n);
                    SseNotificationEvent event = SseNotificationEvent.fromNotification(resp, "notification", Map.of("replayed", true));
                    sendEventToEmitter(active, event);
                }
            }
        } catch (NumberFormatException e) {
            log.debug("Invalid Last-Event-ID format [{}], skipping replay", lastEventIdStr);
        } catch (Exception e) {
            log.error("Error during notification replay for user [{}]: {}", active.getUserId(), e.getMessage());
        }
    }

    /**
     * Sends an event to all active emitters of a specific user within a society (multi-tab support).
     */
    public void sendToUser(Long societyId, Long userId, SseNotificationEvent event) {
        CopyOnWriteArrayList<ActiveEmitter> emitters = userEmitters.get(new EmitterKey(societyId, userId));
        if (emitters == null || emitters.isEmpty()) {
            log.debug("No active SSE emitters found for user [{}] in society [{}]", userId, societyId);
            return;
        }

        log.debug("Dispatching SSE event [{}] type [{}] to [{}] tab(s) for user [{}] in society [{}]",
                event.eventId(), event.notificationType(), emitters.size(), userId, societyId);

        for (ActiveEmitter ae : emitters) {
            sendEventToEmitter(ae, event);
        }
    }

    /**
     * Broadcasts an event to all users holding a specific role within a society
     * (e.g. broadcasting new special handling request to all logged-in RECEPTION staff).
     */
    public void broadcastToRole(Long societyId, UserRole role, SseNotificationEvent event) {
        CopyOnWriteArrayList<ActiveEmitter> emitters = roleEmitters.get(new RoleKey(societyId, role));
        if (emitters == null || emitters.isEmpty()) {
            log.debug("No active SSE emitters for role [{}] in society [{}]", role, societyId);
            return;
        }

        log.debug("Broadcasting SSE event [{}] to [{}] active emitter(s) with role [{}] in society [{}]",
                event.eventId(), emitters.size(), role, societyId);

        for (ActiveEmitter ae : emitters) {
            sendEventToEmitter(ae, event);
        }
    }

    /**
     * Broadcasts an event to all active users within a society.
     */
    public void broadcastToSociety(Long societyId, SseNotificationEvent event) {
        for (ActiveEmitter ae : allEmitters.values()) {
            if (ae.getSocietyId().equals(societyId)) {
                sendEventToEmitter(ae, event);
            }
        }
    }

    private void sendEventToEmitter(ActiveEmitter ae, SseNotificationEvent event) {
        try {
            ae.getEmitter().send(SseEmitter.event()
                    .id(event.eventId())
                    .name(event.eventName())
                    .data(event, MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            log.debug("Error sending SSE event to connection [{}], cleaning up: {}", ae.getConnectionId(), e.getMessage());
            removeEmitter(ae.getConnectionId());
        }
    }

    /**
     * Periodic heartbeat sending an SSE comment every 15 seconds to keep connections open
     * across reverse proxies and detect dead clients.
     */
    @Scheduled(fixedDelay = 15000)
    public void sendHeartbeats() {
        if (allEmitters.isEmpty()) {
            return;
        }

        List<String> deadConnections = new ArrayList<>();
        for (ActiveEmitter ae : allEmitters.values()) {
            try {
                // SSE comment line starts with colon (":")
                ae.getEmitter().send(SseEmitter.event().comment("heartbeat " + System.currentTimeMillis()));
            } catch (Exception e) {
                deadConnections.add(ae.getConnectionId());
            }
        }

        for (String connId : deadConnections) {
            removeEmitter(connId);
        }
    }

    /**
     * Safely unregisters and cleans up an emitter.
     */
    public void removeEmitter(String connectionId) {
        ActiveEmitter ae = allEmitters.remove(connectionId);
        if (ae != null) {
            EmitterKey uKey = new EmitterKey(ae.getSocietyId(), ae.getUserId());
            CopyOnWriteArrayList<ActiveEmitter> uList = userEmitters.get(uKey);
            if (uList != null) {
                uList.remove(ae);
                if (uList.isEmpty()) {
                    userEmitters.remove(uKey);
                }
            }

            RoleKey rKey = new RoleKey(ae.getSocietyId(), ae.getRole());
            CopyOnWriteArrayList<ActiveEmitter> rList = roleEmitters.get(rKey);
            if (rList != null) {
                rList.remove(ae);
                if (rList.isEmpty()) {
                    roleEmitters.remove(rKey);
                }
            }

            try {
                ae.getEmitter().complete();
            } catch (Exception ignored) {
            }
            log.debug("Removed SSE connection [{}] for user [{}] in society [{}]",
                    connectionId, ae.getUserId(), ae.getSocietyId());
        }
    }

    public int getTotalActiveConnections() {
        return allEmitters.size();
    }

    public int getUserConnectionCount(Long societyId, Long userId) {
        List<ActiveEmitter> list = userEmitters.get(new EmitterKey(societyId, userId));
        return list != null ? list.size() : 0;
    }
}
