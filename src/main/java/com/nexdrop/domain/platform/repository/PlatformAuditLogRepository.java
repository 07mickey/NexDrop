package com.nexdrop.domain.platform.repository;

import com.nexdrop.domain.platform.model.PlatformAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PlatformAuditLogRepository extends JpaRepository<PlatformAuditLog, Long> {

    List<PlatformAuditLog> findAllByOrderByCreatedAtDesc();

    List<PlatformAuditLog> findTop10ByOrderByCreatedAtDesc();

    List<PlatformAuditLog> findTop20ByOrderByCreatedAtDesc();

    List<PlatformAuditLog> findByTargetTypeAndTargetIdOrderByCreatedAtDesc(String targetType, String targetId);
}
