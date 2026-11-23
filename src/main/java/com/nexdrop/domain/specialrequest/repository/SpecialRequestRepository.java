package com.nexdrop.domain.specialrequest.repository;

import com.nexdrop.domain.specialrequest.model.SpecialRequest;
import com.nexdrop.domain.specialrequest.model.SpecialRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SpecialRequestRepository extends JpaRepository<SpecialRequest, Long> {

    Optional<SpecialRequest> findByIdAndSocietyId(Long id, Long societyId);

    List<SpecialRequest> findBySocietyIdAndResidentIdOrderByCreatedAtDesc(Long societyId, Long residentId);

    List<SpecialRequest> findBySocietyIdAndStatusOrderByCreatedAtDesc(Long societyId, SpecialRequestStatus status);

    List<SpecialRequest> findBySocietyIdOrderByCreatedAtDesc(Long societyId);

    List<SpecialRequest> findBySocietyIdAndParcelId(Long societyId, Long parcelId);
}
