package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.exception.IllegalBookingStateException;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.BookingType;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.model.HandoverOtpStatus;
import com.nexdrop.domain.delivery.repository.BookingParcelRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
import com.nexdrop.domain.delivery.repository.HandoverOtpRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service managing atomic cancellation and conditional slot capacity release.
 * Implements Section 6 atomic cancellation protocol.
 */
@Service
public class BookingCancellationService {

    private final DeliveryBookingRepository deliveryBookingRepository;
    private final DeliverySlotRepository deliverySlotRepository;
    private final BookingParcelRepository bookingParcelRepository;
    private final HandoverOtpRepository handoverOtpRepository;

    public BookingCancellationService(
            DeliveryBookingRepository deliveryBookingRepository,
            DeliverySlotRepository deliverySlotRepository,
            BookingParcelRepository bookingParcelRepository,
            HandoverOtpRepository handoverOtpRepository) {
        this.deliveryBookingRepository = deliveryBookingRepository;
        this.deliverySlotRepository = deliverySlotRepository;
        this.bookingParcelRepository = bookingParcelRepository;
        this.handoverOtpRepository = handoverOtpRepository;
    }

    /**
     * Atomically cancels a confirmed delivery booking, decrements slot capacity (for doorstep runs),
     * and clears active_parcel_id on bundled parcels.
     *
     * @param societyId tenant society id
     * @param bookingId delivery booking id
     * @return updated DeliveryBooking in CANCELLED status
     */
    @Transactional
    public DeliveryBooking cancelBooking(Long societyId, Long bookingId) {
        // 1. Conditionally transition booking status to CANCELLED
        int updated = deliveryBookingRepository.cancelBookingIfConfirmed(
                bookingId, societyId, BookingStatus.CONFIRMED, BookingStatus.CANCELLED);

        if (updated == 0) {
            DeliveryBooking existing = deliveryBookingRepository.findByIdAndSocietyId(bookingId, societyId)
                    .orElseThrow(() -> new IllegalArgumentException("Booking not found: " + bookingId));
            throw new IllegalBookingStateException(
                    "Cannot cancel booking with id " + bookingId + " because current status is: " + existing.getStatus());
        }

        // 2. Fetch updated booking
        DeliveryBooking booking = deliveryBookingRepository.findByIdAndSocietyId(bookingId, societyId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found: " + bookingId));

        // 3. Conditional slot capacity release
        if (booking.getBookingType() == BookingType.DOORSTEP_DELIVERY && booking.getSlot() != null) {
            deliverySlotRepository.decrementBookedCount(booking.getSlot().getId(), societyId);
        }

        // 4. Invalidate active handover OTP (sets active_booking_id = NULL, status = SUPERSEDED)
        handoverOtpRepository.supersedeActiveOtps(bookingId, societyId, HandoverOtpStatus.SUPERSEDED);

        // 5. Deactivate bundled parcels (sets active_parcel_id = NULL)
        bookingParcelRepository.deactivateParcelsByBookingId(bookingId, societyId);

        return booking;
    }
}

