package com.nexdrop.domain.parcel.repository;

import com.nexdrop.domain.parcel.model.OtpAuthorizationStatus;
import com.nexdrop.domain.parcel.model.ParcelOtpAuthorization;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ParcelOtpAuthorizationRepository extends JpaRepository<ParcelOtpAuthorization, Long> {

    Optional<ParcelOtpAuthorization> findByIdAndSocietyId(Long id, Long societyId);

    List<ParcelOtpAuthorization> findBySocietyIdAndParcelIdOrderByRequestedAtDesc(Long societyId, Long parcelId);

    List<ParcelOtpAuthorization> findBySocietyIdAndResidentIdOrderByRequestedAtDesc(Long societyId, Long residentId);

    List<ParcelOtpAuthorization> findBySocietyIdAndParcelIdAndStatus(Long societyId, Long parcelId, OtpAuthorizationStatus status);

    Optional<ParcelOtpAuthorization> findFirstBySocietyIdAndParcelIdOrderByRequestedAtDesc(Long societyId, Long parcelId);

    Optional<ParcelOtpAuthorization> findFirstBySocietyIdAndParcelIdAndStatus(
            Long societyId, Long parcelId, OtpAuthorizationStatus status);

    /**
     * Concurrency-safe atomic consumption query.
     * Transitions an APPROVED authorization to CONSUMED atomically in a single statement.
     * Prevents race conditions or double reveals across concurrent threads.
     * Returns 1 if successfully transitioned, or 0 if state was not APPROVED, already consumed, expired, or wrong staff.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ParcelOtpAuthorization a SET a.status = :consumedStatus, a.consumedAt = :now, a.version = a.version + 1 " +
           "WHERE a.id = :authId AND a.society.id = :societyId AND a.status = :approvedStatus " +
           "AND a.requestingStaff.id = :staffId AND (a.expiresAt IS NULL OR a.expiresAt > :now)")
    int consumeAuthorizationAtomically(
            @Param("authId") Long authId,
            @Param("societyId") Long societyId,
            @Param("staffId") Long staffId,
            @Param("approvedStatus") OtpAuthorizationStatus approvedStatus,
            @Param("consumedStatus") OtpAuthorizationStatus consumedStatus,
            @Param("now") LocalDateTime now);
}
