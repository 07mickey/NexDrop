package com.nexdrop.domain.parcel.repository;

import com.nexdrop.domain.parcel.model.ParcelPhoto;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for ParcelPhoto entities.
 */
@Repository
public interface ParcelPhotoRepository extends JpaRepository<ParcelPhoto, Long> {

    Optional<ParcelPhoto> findByIdAndSocietyId(Long id, Long societyId);

    List<ParcelPhoto> findBySocietyIdAndParcelId(Long societyId, Long parcelId);

    List<ParcelPhoto> findBySocietyIdAndIntakeId(Long societyId, Long intakeId);
}

