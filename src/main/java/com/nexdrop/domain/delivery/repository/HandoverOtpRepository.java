package com.nexdrop.domain.delivery.repository;

import com.nexdrop.domain.delivery.model.HandoverOtp;
import com.nexdrop.domain.delivery.model.HandoverOtpStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for HandoverOtp entities.
 */
@Repository
public interface HandoverOtpRepository extends JpaRepository<HandoverOtp, Long> {

    Optional<HandoverOtp> findByIdAndSocietyId(Long id, Long societyId);

    Optional<HandoverOtp> findByActiveBookingId(Long activeBookingId);

    Optional<HandoverOtp> findBySocietyIdAndActiveBookingId(Long societyId, Long activeBookingId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM HandoverOtp o WHERE o.activeBookingId = :bookingId AND o.society.id = :societyId")
    Optional<HandoverOtp> findActiveByBookingIdAndSocietyIdWithLock(
            @Param("bookingId") Long bookingId,
            @Param("societyId") Long societyId);

    Optional<HandoverOtp> findTopBySocietyIdAndBookingIdOrderByCreatedAtDesc(Long societyId, Long bookingId);

    List<HandoverOtp> findBySocietyIdAndBookingIdOrderByCreatedAtDesc(Long societyId, Long bookingId);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE HandoverOtp o SET o.status = :supersededStatus, o.activeBookingId = NULL " +
            "WHERE o.booking.id = :bookingId AND o.society.id = :societyId AND o.activeBookingId IS NOT NULL")
    int supersedeActiveOtps(
            @Param("bookingId") Long bookingId,
            @Param("societyId") Long societyId,
            @Param("supersededStatus") HandoverOtpStatus supersededStatus);
}

