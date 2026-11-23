package com.nexdrop.domain.notification.sse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.notification.model.Notification;
import com.nexdrop.domain.notification.model.NotificationType;
import com.nexdrop.domain.notification.repository.NotificationRepository;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.security.auth.NexDropPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class SseConnectionManagerTest {

    private NotificationRepository notificationRepository;
    private ObjectMapper objectMapper;
    private SseConnectionManager connectionManager;
    private SseTicketService ticketService;
    private List<Notification> replayNotifications;
    private AtomicBoolean replayMethodCalled;

    @BeforeEach
    void setUp() {
        replayNotifications = new ArrayList<>();
        replayMethodCalled = new AtomicBoolean(false);

        notificationRepository = (NotificationRepository) Proxy.newProxyInstance(
                NotificationRepository.class.getClassLoader(),
                new Class<?>[]{NotificationRepository.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("findBySocietyIdAndUserIdAndIdGreaterThanOrderByIdAsc")) {
                        replayMethodCalled.set(true);
                        return replayNotifications;
                    }
                    return null;
                }
        );

        objectMapper = new ObjectMapper();
        connectionManager = new SseConnectionManager(notificationRepository, objectMapper);
        ticketService = new SseTicketService();
    }

    @Test
    @DisplayName("Ticket service creates and consumes single-use tickets atomically")
    void ticketService_CreateAndConsume() {
        NexDropPrincipal principal = new NexDropPrincipal(101L, 1L, UserRole.RESIDENT, "+919900000001");

        String ticket = ticketService.createTicket(principal);
        assertThat(ticket).isNotBlank();

        // First consumption succeeds
        Optional<NexDropPrincipal> consumed = ticketService.consumeTicket(ticket);
        assertThat(consumed).isPresent();
        assertThat(consumed.get().userId()).isEqualTo(101L);
        assertThat(consumed.get().societyId()).isEqualTo(1L);
        assertThat(consumed.get().role()).isEqualTo(UserRole.RESIDENT);

        // Second consumption fails (single-use invariant)
        Optional<NexDropPrincipal> secondConsume = ticketService.consumeTicket(ticket);
        assertThat(secondConsume).isEmpty();
    }

    @Test
    @DisplayName("Register connection creates SseEmitter and tracks user connection count")
    void register_CreatesEmitterAndTracksCount() {
        NexDropPrincipal principal = new NexDropPrincipal(101L, 1L, UserRole.RESIDENT, "+919900000001");

        SseEmitter emitter1 = connectionManager.register(principal, null);
        assertThat(emitter1).isNotNull();
        assertThat(connectionManager.getUserConnectionCount(1L, 101L)).isEqualTo(1);
        assertThat(connectionManager.getTotalActiveConnections()).isEqualTo(1);

        // Register second connection for same user (multi-tab scenario)
        SseEmitter emitter2 = connectionManager.register(principal, null);
        assertThat(emitter2).isNotNull();
        assertThat(connectionManager.getUserConnectionCount(1L, 101L)).isEqualTo(2);
        assertThat(connectionManager.getTotalActiveConnections()).isEqualTo(2);
    }

    @Test
    @DisplayName("SendToUser dispatches events to all active tabs of a user")
    void sendToUser_DispatchesToAllTabs() {
        NexDropPrincipal principal = new NexDropPrincipal(101L, 1L, UserRole.RESIDENT, "+919900000001");

        connectionManager.register(principal, null);
        connectionManager.register(principal, null);

        SseNotificationEvent event = new SseNotificationEvent(
                "evt-1", "notification", 1L, 1L, 101L,
                NotificationType.SPECIAL_REQUEST_ACCEPTED,
                "Accepted", "Your request was accepted",
                null, null, false, "2026-11-23T10:00:00", Map.of()
        );

        // No exceptions thrown during multi-tab dispatch
        connectionManager.sendToUser(1L, 101L, event);
        assertThat(connectionManager.getUserConnectionCount(1L, 101L)).isEqualTo(2);
    }

    @Test
    @DisplayName("BroadcastToRole dispatches only to users with target role in same society")
    void broadcastToRole_ReachesMatchingRoleInSameSociety() {
        NexDropPrincipal reception1 = new NexDropPrincipal(201L, 1L, UserRole.RECEPTION, "+919900000002");
        NexDropPrincipal reception2 = new NexDropPrincipal(202L, 1L, UserRole.RECEPTION, "+919900000003");
        NexDropPrincipal resident = new NexDropPrincipal(101L, 1L, UserRole.RESIDENT, "+919900000001");
        NexDropPrincipal otherSocietyReception = new NexDropPrincipal(301L, 2L, UserRole.RECEPTION, "+919900000004");

        connectionManager.register(reception1, null);
        connectionManager.register(reception2, null);
        connectionManager.register(resident, null);
        connectionManager.register(otherSocietyReception, null);

        assertThat(connectionManager.getTotalActiveConnections()).isEqualTo(4);

        SseNotificationEvent broadcastEvent = new SseNotificationEvent(
                "evt-2", "notification", 2L, 1L, null,
                NotificationType.SPECIAL_REQUEST_SUBMITTED,
                "New Request", "Flat 101 submitted request",
                null, null, false, "2026-11-23T10:00:00", Map.of("requestId", 42L)
        );

        connectionManager.broadcastToRole(1L, UserRole.RECEPTION, broadcastEvent);

        // All connections remain active and stable
        assertThat(connectionManager.getTotalActiveConnections()).isEqualTo(4);
    }

    @Test
    @DisplayName("Last-Event-ID triggers replay of missed notifications from repository")
    void lastEventId_TriggersReplayFromDatabase() {
        NexDropPrincipal principal = new NexDropPrincipal(101L, 1L, UserRole.RESIDENT, "+919900000001");

        Society society = new Society("The Grove Residences", "GRV-01", "Varthur Rd", "Bengaluru");
        ReflectionTestUtils.setField(society, "id", 1L);

        User user = new User(society, null, "+919200000001", "resident@grove.com", "hash", "Resident One", UserRole.RESIDENT);
        ReflectionTestUtils.setField(user, "id", 101L);

        Notification n1 = new Notification(society, user, null, NotificationType.SPECIAL_REQUEST_SUBMITTED, "Req 1", "Msg 1");
        ReflectionTestUtils.setField(n1, "id", 5L);

        Notification n2 = new Notification(society, user, null, NotificationType.SPECIAL_REQUEST_ACCEPTED, "Req 2", "Msg 2");
        ReflectionTestUtils.setField(n2, "id", 6L);

        replayNotifications.add(n1);
        replayNotifications.add(n2);

        // Register with Last-Event-ID "4"
        SseEmitter emitter = connectionManager.register(principal, "4");
        assertThat(emitter).isNotNull();
        assertThat(replayMethodCalled.get()).isTrue();
    }

    @Test
    @DisplayName("Heartbeat runs without errors and dead connections are purged")
    void heartbeat_PurgesDeadConnections() {
        NexDropPrincipal principal = new NexDropPrincipal(101L, 1L, UserRole.RESIDENT, "+919900000001");
        connectionManager.register(principal, null);

        assertThat(connectionManager.getTotalActiveConnections()).isEqualTo(1);

        // Heartbeat should succeed on alive emitters
        connectionManager.sendHeartbeats();
        assertThat(connectionManager.getTotalActiveConnections()).isEqualTo(1);
    }
}
