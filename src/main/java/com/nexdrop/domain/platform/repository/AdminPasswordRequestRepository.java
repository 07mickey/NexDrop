package com.nexdrop.domain.platform.repository;

import com.nexdrop.domain.platform.model.AdminPasswordRequest;
import com.nexdrop.domain.platform.model.AdminPasswordRequestStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminPasswordRequestRepository extends JpaRepository<AdminPasswordRequest, Long> {
    List<AdminPasswordRequest> findAllByOrderByCreatedAtDesc();
    List<AdminPasswordRequest> findByStatusOrderByCreatedAtDesc(AdminPasswordRequestStatus status);
    boolean existsByAdminIdAndStatus(Long adminId, AdminPasswordRequestStatus status);
}
