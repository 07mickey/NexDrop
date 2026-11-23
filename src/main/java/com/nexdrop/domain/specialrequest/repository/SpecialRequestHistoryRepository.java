package com.nexdrop.domain.specialrequest.repository;

import com.nexdrop.domain.specialrequest.model.SpecialRequestHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SpecialRequestHistoryRepository extends JpaRepository<SpecialRequestHistory, Long> {

    List<SpecialRequestHistory> findBySpecialRequestIdAndSocietyIdOrderByCreatedAtAsc(Long specialRequestId, Long societyId);
}
