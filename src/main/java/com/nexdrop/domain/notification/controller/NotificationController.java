package com.nexdrop.domain.notification.controller;

import com.nexdrop.domain.notification.dto.NotificationResponse;
import com.nexdrop.domain.notification.service.NotificationService;
import com.nexdrop.domain.notification.sse.SseConnectionManager;
import com.nexdrop.domain.notification.sse.SseTicketService;
import com.nexdrop.security.auth.NexDropPrincipal;
import com.nexdrop.security.auth.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "In-App Notifications", description = "Endpoints for fetching and streaming real-time notifications via SSE")
public class NotificationController {

    private final NotificationService notificationService;
    private final SseTicketService sseTicketService;
    private final SseConnectionManager sseConnectionManager;

    public NotificationController(
            NotificationService notificationService,
            SseTicketService sseTicketService,
            SseConnectionManager sseConnectionManager) {
        this.notificationService = notificationService;
        this.sseTicketService = sseTicketService;
        this.sseConnectionManager = sseConnectionManager;
    }

    @PostMapping("/stream/ticket")
    @Operation(summary = "Generate Single-Use SSE Connection Ticket",
            description = "Issues a short-lived (60s), single-use ticket to establish an EventSource connection without exposing JWT in URLs")
    public ResponseEntity<Map<String, Object>> generateStreamTicket() {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }

        String ticket = sseTicketService.createTicket(principal);
        return ResponseEntity.ok(Map.of(
                "ticket", ticket,
                "expiresInSeconds", 60
        ));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Subscribe to Real-Time Notification Stream (SSE)",
            description = "Establishes a long-lived Server-Sent Events stream using a single-use ticket or Bearer authentication")
    public SseEmitter streamNotifications(
            @RequestParam(name = "ticket", required = false) String ticket,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventIdHeader,
            @RequestParam(name = "lastEventId", required = false) String lastEventIdParam) {

        NexDropPrincipal principal = null;

        // 1. Try single-use ticket authentication (preferred for browser EventSource)
        if (ticket != null && !ticket.isBlank()) {
            principal = sseTicketService.consumeTicket(ticket).orElse(null);
            if (principal == null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid or expired SSE connection ticket");
            }
        }

        // 2. Fall back to standard SecurityContext (e.g. fetch stream or integration test with Bearer header)
        if (principal == null) {
            principal = SecurityUtils.getCurrentPrincipal();
        }

        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required: valid ticket or Bearer token is missing");
        }

        String lastEventId = (lastEventIdHeader != null && !lastEventIdHeader.isBlank())
                ? lastEventIdHeader
                : lastEventIdParam;

        return sseConnectionManager.register(principal, lastEventId);
    }

    @GetMapping
    @Operation(summary = "List Authenticated User's Notifications", description = "Retrieves in-app alerts and notifications in descending chronological order")
    public ResponseEntity<List<NotificationResponse>> listNotifications() {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }

        List<NotificationResponse> list = notificationService.getUserNotifications(
                principal.societyId(), principal.userId());
        return ResponseEntity.ok(list);
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Get Unread Notifications Count")
    public ResponseEntity<Map<String, Long>> getUnreadCount() {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }

        long count = notificationService.getUnreadCount(principal.societyId(), principal.userId());
        return ResponseEntity.ok(Map.of("unreadCount", count));
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark Notification As Read")
    public ResponseEntity<Void> markAsRead(@PathVariable("id") Long id) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }

        notificationService.markNotificationAsRead(id, principal.societyId(), principal.userId());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Mark All Notifications As Read")
    public ResponseEntity<Map<String, Object>> markAllAsRead() {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }

        int count = notificationService.markAllAsRead(principal.societyId(), principal.userId());
        return ResponseEntity.ok(Map.of(
                "markedCount", count,
                "status", "SUCCESS"
        ));
    }
}
