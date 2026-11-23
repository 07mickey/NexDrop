package com.nexdrop.domain.delivery.repository;

import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for DeliveryBooking entities.
 */
@Repository
public interface DeliveryBookingRepository extends JpaRepository<DeliveryBooking, Long> {

    Optional<DeliveryBooking> findByIdAndSocietyId(Long id, Long societyId);

    @Query("SELECT b FROM DeliveryBooking b JOIN FETCH b.unit JOIN FETCH b.resident LEFT JOIN FETCH b.slot WHERE b.id = :id AND b.society.id = :societyId")
    Optional<DeliveryBooking> findByIdAndSocietyIdWithDetails(@Param("id") Long id, @Param("societyId") Long societyId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM DeliveryBooking b WHERE b.id = :id AND b.society.id = :societyId")
    Optional<DeliveryBooking> findByIdAndSocietyIdWithLock(@Param("id") Long id, @Param("societyId") Long societyId);

    Optional<DeliveryBooking> findBySocietyIdAndResidentIdAndIdempotencyKeyHash(
            Long societyId, Long residentId, String idempotencyKeyHash);

    List<DeliveryBooking> findBySocietyIdAndUnitIdOrderByCreatedAtDesc(Long societyId, Long unitId);

    List<DeliveryBooking> findBySocietyIdAndStatus(Long societyId, BookingStatus status);

    List<DeliveryBooking> findBySocietyIdAndSlotId(Long societyId, Long slotId);

    /**
     * Atomically transitions booking status from CONFIRMED to CANCELLED.
     * Prevents double-cancellation and ensures only active confirmed bookings are cancelled.
     *
     * @param bookingId the booking id
     * @param societyId the tenant society id
     * @param confirmedStatus status required for cancellation (typically CONFIRMED)
     * @param cancelledStatus new status to set (typically CANCELLED)
     * @return rows affected (1 if cancelled, 0 if not found or not in CONFIRMED status)
     */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE DeliveryBooking b SET b.status = :cancelledStatus " +
            "WHERE b.id = :bookingId AND b.society.id = :societyId AND b.status = :confirmedStatus")
    int cancelBookingIfConfirmed(@Param("bookingId") Long bookingId,
                                 @Param("societyId") Long societyId,
                                 @Param("confirmedStatus") BookingStatus confirmedStatus,
                                 @Param("cancelledStatus") BookingStatus cancelledStatus);
}

