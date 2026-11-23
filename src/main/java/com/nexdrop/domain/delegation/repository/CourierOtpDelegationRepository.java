package com.nexdrop.domain.delegation.repository;

import com.nexdrop.domain.delegation.model.CourierOtpDelegation;
import com.nexdrop.domain.delegation.model.CourierOtpStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for CourierOtpDelegation entities.
 * Scoped by society_id to preserve tenant isolation (C1).
 */
@Repository
public interface CourierOtpDelegationRepository extends JpaRepository<CourierOtpDelegation, Long> {

    Optional<CourierOtpDelegation> findByIdAndSocietyId(Long id, Long societyId);

    Optional<CourierOtpDelegation> findBySocietyIdAndParcelIdAndActiveParcelIdNotNull(Long societyId, Long parcelId);

    List<CourierOtpDelegation> findBySocietyIdAndParcelIdOrderByCreatedAtDesc(Long societyId, Long parcelId);

    List<CourierOtpDelegation> findBySocietyIdAndStatus(Long societyId, CourierOtpStatus status);
}

