package com.nexdrop.domain.notification.sse;

import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.security.auth.NexDropPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service managing cryptographically secure, short-lived, single-use tickets
 * for establishing Server-Sent Events (SSE) connections.
 *
 * Avoids exposing long-lived JWT access tokens in query parameters or browser EventSource URLs.
 */
@Service
public class SseTicketService {

    private static final Logger log = LoggerFactory.getLogger(SseTicketService.class);
    private static final int TICKET_VALIDITY_SECONDS = 60;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public record TicketData(
            String ticket,
            Long userId,
            Long societyId,
            UserRole role,
            String phoneNumber,
            Instant expiresAt
    ) {
        public boolean isExpired() {
            return Instant.now().isAfter(expiresAt);
        }
    }

    private final Map<String, TicketData> activeTickets = new ConcurrentHashMap<>();

    /**
     * Issues a new single-use SSE ticket for an authenticated user.
     *
     * @param principal the authenticated caller principal
     * @return opaque, random URL-safe ticket token
     */
    public String createTicket(NexDropPrincipal principal) {
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new IllegalArgumentException("Principal must be authenticated with valid userId and societyId");
        }

        byte[] randomBytes = new byte[32];
        SECURE_RANDOM.nextBytes(randomBytes);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        Instant expiresAt = Instant.now().plusSeconds(TICKET_VALIDITY_SECONDS);
        TicketData data = new TicketData(ticket, principal.userId(), principal.societyId(), principal.role(), principal.phoneNumber(), expiresAt);
        activeTickets.put(ticket, data);

        log.debug("Issued single-use SSE ticket for user [{}] in society [{}] with role [{}]",
                principal.userId(), principal.societyId(), principal.role());
        return ticket;
    }

    /**
     * Atomically consumes and invalidates a single-use ticket.
     *
     * @param ticket the ticket token provided by client
     * @return populated NexDropPrincipal if valid and unexpired, or empty
     */
    public Optional<NexDropPrincipal> consumeTicket(String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return Optional.empty();
        }

        TicketData data = activeTickets.remove(ticket.trim());
        if (data == null) {
            log.warn("Attempted to consume invalid or already consumed SSE ticket");
            return Optional.empty();
        }

        if (data.isExpired()) {
            log.warn("Attempted to consume expired SSE ticket for user [{}]", data.userId());
            return Optional.empty();
        }

        log.debug("Successfully consumed single-use SSE ticket for user [{}] in society [{}]",
                data.userId(), data.societyId());
        return Optional.of(new NexDropPrincipal(data.userId(), data.societyId(), data.role(), data.phoneNumber()));
    }

    /**
     * Periodically cleans up expired tickets.
     */
    @Scheduled(fixedDelay = 60000)
    public void cleanupExpiredTickets() {
        activeTickets.entrySet().removeIf(entry -> entry.getValue().isExpired());
    }

    public int getActiveTicketCount() {
        return activeTickets.size();
    }
}
