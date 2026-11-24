package com.nexdrop.domain.admin.repository;

import com.nexdrop.domain.admin.model.SystemBootstrap;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SystemBootstrapRepository extends JpaRepository<SystemBootstrap, Long> {

    Optional<SystemBootstrap> findByBootstrapKey(String bootstrapKey);

    boolean existsByBootstrapKeyAndIsCompletedTrue(String bootstrapKey);
}
