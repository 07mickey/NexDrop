package com.nexdrop.domain.admin.service;

import com.nexdrop.domain.admin.model.AccountAuditLog;
import com.nexdrop.domain.admin.repository.AccountAuditLogRepository;
import com.nexdrop.domain.user.model.Society;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountAuditService {

    private final AccountAuditLogRepository auditLogRepository;

    public AccountAuditService(AccountAuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void recordAction(Society society, Long targetUserId, Long actorUserId,
                             String action, String role, String details, String ipAddress) {
        AccountAuditLog log = new AccountAuditLog(
                society,
                targetUserId,
                actorUserId,
                action,
                role,
                details != null ? (details.length() > 500 ? details.substring(0, 500) : details) : null,
                ipAddress
        );
        auditLogRepository.save(log);
    }
}
