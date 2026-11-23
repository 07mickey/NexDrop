package com.nexdrop.domain.user.repository;

import com.nexdrop.domain.user.model.Building;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for Building entities.
 */
@Repository
public interface BuildingRepository extends JpaRepository<Building, Long> {

    List<Building> findBySocietyId(Long societyId);

    Optional<Building> findBySocietyIdAndName(Long societyId, String name);

    boolean existsBySocietyIdAndName(Long societyId, String name);
}

