package com.nexdrop.domain.parcel.repository;

import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for Parcel entities.
 */
@Repository
public interface ParcelRepository extends JpaRepository<Parcel, Long> {

       Optional<Parcel> findByIdAndSocietyId(Long id, Long societyId);

       List<Parcel> findBySocietyId(Long societyId);

       long countBySocietyId(Long societyId);

    long countByStatus(ParcelStatus status);

    long countByStatusIn(java.util.Collection<ParcelStatus> statuses);

    long countBySocietyIdAndStatus(Long societyId, ParcelStatus status);

    long countBySocietyIdAndStatusIn(Long societyId, java.util.Collection<ParcelStatus> statuses);

       List<Parcel> findBySocietyIdAndResidentId(Long societyId, Long residentId);

       List<Parcel> findBySocietyIdAndUnitId(Long societyId, Long unitId);

       List<Parcel> findBySocietyIdAndUnitIdAndStatus(Long societyId, Long unitId, ParcelStatus status);

       List<Parcel> findBySocietyIdAndCourierPartnerAndTrackingNumber(Long societyId, String courierPartner,
                     String trackingNumber);

       List<Parcel> findBySocietyIdAndTrackingNumber(Long societyId, String trackingNumber);

       List<Parcel> findBySocietyIdAndStatus(Long societyId, ParcelStatus status);

       /**
        * Atomically consumes the parcel's initial OTP reveal entitlement.
        * Guaranteed to succeed exactly once even under concurrent reveal attempts.
        * Returns 1 if consumed successfully, or 0 if already consumed or invalid.
        */
       @Modifying(clearAutomatically = true, flushAutomatically = true)
       @Query("UPDATE Parcel p SET p.initialRevealConsumed = true, p.initialRevealedAt = :now, p.initialRevealedByStaff = :staff "
                     +
                     "WHERE p.id = :parcelId AND p.society.id = :societyId AND p.isOtpRequired = true AND p.initialRevealConsumed = false")
       int consumeInitialRevealAtomically(
                     @Param("parcelId") Long parcelId,
                     @Param("societyId") Long societyId,
                     @Param("staff") User staff,
                     @Param("now") LocalDateTime now);
}
