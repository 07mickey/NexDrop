package com.nexdrop.domain.parcel.repository;

import com.nexdrop.domain.parcel.model.ParcelOtpAuthorizationHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ParcelOtpAuthorizationHistoryRepository extends JpaRepository<ParcelOtpAuthorizationHistory, Long> {

    List<ParcelOtpAuthorizationHistory> findBySocietyIdAndParcelIdOrderByCreatedAtDesc(Long societyId, Long parcelId);

    List<ParcelOtpAuthorizationHistory> findBySocietyIdAndAuthorizationIdOrderByCreatedAtDesc(Long societyId, Long authorizationId);
}
