package com.nexdrop.domain.admin.repository;

import com.nexdrop.domain.admin.model.AccountAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AccountAuditLogRepository extends JpaRepository<AccountAuditLog, Long> {

    List<AccountAuditLog> findTop50BySocietyIdOrderByCreatedAtDesc(Long societyId);

    List<AccountAuditLog> findBySocietyIdOrderByCreatedAtDesc(Long societyId);
}
