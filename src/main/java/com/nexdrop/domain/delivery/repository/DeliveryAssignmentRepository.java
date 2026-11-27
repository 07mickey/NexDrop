package com.nexdrop.domain.delivery.repository;

import com.nexdrop.domain.delivery.model.AssignmentStatus;
import com.nexdrop.domain.delivery.model.DeliveryAssignment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for DeliveryAssignment entities.
 */
@Repository
public interface DeliveryAssignmentRepository extends JpaRepository<DeliveryAssignment, Long> {

        Optional<DeliveryAssignment> findByIdAndSocietyId(Long id, Long societyId);

        Optional<DeliveryAssignment> findBySocietyIdAndBookingIdAndStatusIn(
                        Long societyId, Long bookingId, Collection<AssignmentStatus> statuses);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT a FROM DeliveryAssignment a WHERE a.society.id = :societyId AND a.booking.id = :bookingId AND a.status IN :statuses")
        List<DeliveryAssignment> findBySocietyIdAndBookingIdAndStatusInWithLock(
                        @Param("societyId") Long societyId,
                        @Param("bookingId") Long bookingId,
                        @Param("statuses") Collection<AssignmentStatus> statuses);

        List<DeliveryAssignment> findBySocietyIdAndBookingIdOrderByAssignedAtDesc(Long societyId, Long bookingId);

        List<DeliveryAssignment> findBySocietyIdAndRunnerIdAndStatus(Long societyId, Long runnerId,
                        AssignmentStatus status);

        List<DeliveryAssignment> findBySocietyIdAndRunnerIdOrderByAssignedAtDesc(Long societyId, Long runnerId);

        List<DeliveryAssignment> findBySocietyIdAndStatus(Long societyId, AssignmentStatus status);

        List<DeliveryAssignment> findBySocietyIdOrderByAssignedAtDesc(Long societyId);

    long countByStatus(AssignmentStatus status);

    long countBySocietyIdAndStatus(Long societyId, AssignmentStatus status);
}
