package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.exception.DuplicateActiveParcelBookingException;
import com.nexdrop.domain.delivery.exception.MismatchedIdempotencyPayloadException;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

/**
 * Isolated fresh read-only boundary for resolving idempotency replays (C6 Step 2).
 * Invoked when an initial booking attempt fails due to a UniqueKeyViolation on uk_booking_resident_idempotency.
 */
@Service
public class BookingReplayService {

    private final DeliveryBookingRepository deliveryBookingRepository;

    public BookingReplayService(DeliveryBookingRepository deliveryBookingRepository) {
        this.deliveryBookingRepository = deliveryBookingRepository;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public DeliveryBooking resolveReplay(Long societyId, Long residentId, String idempotencyKeyHash, String incomingPayloadHash) {
        Optional<DeliveryBooking> existing = deliveryBookingRepository
                .findBySocietyIdAndResidentIdAndIdempotencyKeyHash(societyId, residentId, idempotencyKeyHash);

        if (existing.isEmpty()) {
            // The constraint violation in the execution service was not on idempotency key,
            // but rather on active_parcel_id (concurrent duplicate booking of the same parcel)
            throw new DuplicateActiveParcelBookingException("Duplicate booking detected on concurrent active parcel constraint");
        }

        DeliveryBooking booking = existing.get();
        if (!booking.getRequestPayloadHash().equals(incomingPayloadHash)) {
            throw new MismatchedIdempotencyPayloadException(
                    "Idempotency key reused with mismatched request payload hash. Key: " + idempotencyKeyHash);
        }

        // Return existing booking (Idempotent replay, zero capacity impact, HTTP 200 OK semantics)
        return booking;
    }
}

