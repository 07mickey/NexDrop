package com.nexdrop.domain.parcel.repository;

import com.nexdrop.domain.parcel.model.ParcelIntake;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for ParcelIntake entities.
 */
@Repository
public interface ParcelIntakeRepository extends JpaRepository<ParcelIntake, Long> {

    Optional<ParcelIntake> findByIdAndSocietyId(Long id, Long societyId);

    List<ParcelIntake> findBySocietyIdAndParcelId(Long societyId, Long parcelId);

    List<ParcelIntake> findBySocietyIdAndStaffId(Long societyId, Long staffId);
}

