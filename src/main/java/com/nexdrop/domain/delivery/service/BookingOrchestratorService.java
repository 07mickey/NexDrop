package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.dto.BookingCreationCommand;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Outer Orchestrator Service managing the C6 transaction boundary separation.
 * Must NOT execute under an active transaction so that child transaction rollbacks
 * do not mark the caller boundary as rollback-only.
 */
@Service
public class BookingOrchestratorService {

    private final BookingExecutionService bookingExecutionService;
    private final BookingReplayService bookingReplayService;

    public BookingOrchestratorService(
            BookingExecutionService bookingExecutionService,
            BookingReplayService bookingReplayService) {
        this.bookingExecutionService = bookingExecutionService;
        this.bookingReplayService = bookingReplayService;
    }

    /**
     * Attempts booking creation in an isolated REQUIRES_NEW transaction.
     * If a duplicate key violation occurs (e.g. concurrent or repeated idempotency key),
     * recovers in a fresh read-only transaction to verify whether it is a legitimate idempotent replay
     * (returns existing booking) or an invalid reuse with mismatched payload (throws HTTP 409 exception).
     *
     * @param command resident's booking creation command
     * @return created or replayed DeliveryBooking
     */
    public DeliveryBooking bookDelivery(BookingCreationCommand command) {
        try {
            return bookingExecutionService.attemptBookingCreation(command);
        } catch (DataIntegrityViolationException ex) {
            return bookingReplayService.resolveReplay(
                    command.societyId(),
                    command.residentId(),
                    command.idempotencyKeyHash(),
                    command.requestPayloadHash()
            );
        }
    }
}

