package com.nexdrop.domain.delivery.repository;

import com.nexdrop.domain.delivery.model.DeliveryAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for DeliveryAttempt entities.
 * Note: DeliveryAttempt is an append-only audit log; no mutation queries should be added.
 */
@Repository
public interface DeliveryAttemptRepository extends JpaRepository<DeliveryAttempt, Long> {

    Optional<DeliveryAttempt> findByIdAndSocietyId(Long id, Long societyId);

    List<DeliveryAttempt> findBySocietyIdAndBookingIdOrderByAttemptNumberAsc(Long societyId, Long bookingId);

    List<DeliveryAttempt> findBySocietyIdAndAssignmentIdOrderByAttemptNumberAsc(Long societyId, Long assignmentId);

    int countBySocietyIdAndBookingId(Long societyId, Long bookingId);
}

