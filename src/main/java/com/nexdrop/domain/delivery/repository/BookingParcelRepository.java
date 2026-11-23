package com.nexdrop.domain.delivery.repository;

import com.nexdrop.domain.delivery.model.BookingParcel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for BookingParcel association entities.
 */
@Repository
public interface BookingParcelRepository extends JpaRepository<BookingParcel, Long> {

    List<BookingParcel> findBySocietyIdAndBookingId(Long societyId, Long bookingId);

    @Query("SELECT bp FROM BookingParcel bp JOIN FETCH bp.parcel WHERE bp.society.id = :societyId AND bp.booking.id = :bookingId")
    List<BookingParcel> findBySocietyIdAndBookingIdWithParcel(@Param("societyId") Long societyId, @Param("bookingId") Long bookingId);

    List<BookingParcel> findByBookingId(Long bookingId);

    Optional<BookingParcel> findBySocietyIdAndActiveParcelId(Long societyId, Long activeParcelId);

    Optional<BookingParcel> findByActiveParcelId(Long activeParcelId);

    List<BookingParcel> findBySocietyIdAndParcelId(Long societyId, Long parcelId);

    /**
     * Atomically clears active_parcel_id to null for all parcels bundled with the given booking.
     * Releases parcels back to the pool so they can be re-booked if needed.
     *
     * @param bookingId the booking id
     * @param societyId the tenant society id
     * @return rows affected
     */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE BookingParcel bp SET bp.activeParcelId = null " +
            "WHERE bp.booking.id = :bookingId AND bp.society.id = :societyId AND bp.activeParcelId IS NOT NULL")
    int deactivateParcelsByBookingId(@Param("bookingId") Long bookingId, @Param("societyId") Long societyId);
}

