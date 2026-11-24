package com.nexdrop.domain.user.repository;

import com.nexdrop.domain.user.model.ApartmentUnit;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for ApartmentUnit entities.
 */
@Repository
public interface ApartmentUnitRepository extends JpaRepository<ApartmentUnit, Long> {

    List<ApartmentUnit> findBySocietyId(Long societyId);

    @org.springframework.data.jpa.repository.Query("SELECT u FROM ApartmentUnit u LEFT JOIN FETCH u.building WHERE u.society.id = :societyId")
    List<ApartmentUnit> findBySocietyIdWithBuilding(@org.springframework.data.repository.query.Param("societyId") Long societyId);

    List<ApartmentUnit> findByBuildingId(Long buildingId);

    Optional<ApartmentUnit> findByBuildingIdAndUnitNumber(Long buildingId, String unitNumber);

    Optional<ApartmentUnit> findBySocietyIdAndUnitNumber(Long societyId, String unitNumber);

    Optional<ApartmentUnit> findByIdAndSocietyId(Long id, Long societyId);
}

