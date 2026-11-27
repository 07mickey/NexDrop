package com.nexdrop.domain.platform.repository;

import com.nexdrop.domain.platform.model.PlatformBootstrap;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PlatformBootstrapRepository extends JpaRepository<PlatformBootstrap, Long> {

    Optional<PlatformBootstrap> findByBootstrapKey(String bootstrapKey);

    boolean existsByIsCompletedTrue();
}
