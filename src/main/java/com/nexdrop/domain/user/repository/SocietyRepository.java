package com.nexdrop.domain.user.repository;

import com.nexdrop.domain.user.model.Society;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for Society entities.
 */
@Repository
public interface SocietyRepository extends JpaRepository<Society, Long> {

    Optional<Society> findByCode(String code);

    boolean existsByCode(String code);
}

