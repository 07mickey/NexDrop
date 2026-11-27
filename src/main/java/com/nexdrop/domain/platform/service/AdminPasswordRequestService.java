package com.nexdrop.domain.platform.service;

import com.nexdrop.domain.platform.dto.*;
import com.nexdrop.domain.platform.model.AdminPasswordRequest;
import com.nexdrop.domain.platform.model.AdminPasswordRequestStatus;
import com.nexdrop.domain.platform.repository.AdminPasswordRequestRepository;
import com.nexdrop.domain.platform.repository.PlatformAuditLogRepository;
import com.nexdrop.domain.platform.model.PlatformAuditLog;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.exception.ResourceNotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminPasswordRequestService {

    private final AdminPasswordRequestRepository requestRepository;
    private final UserRepository userRepository;
    private final PlatformAuditLogRepository auditLogRepository;
    private final PlatformService platformService;

    public AdminPasswordRequestService(AdminPasswordRequestRepository requestRepository,
                                       UserRepository userRepository,
                                       PlatformAuditLogRepository auditLogRepository,
                                       PlatformService platformService) {
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
        this.platformService = platformService;
    }

    @Transactional
    public AdminPasswordRequestSubmittedResponse submit(SubmitAdminPasswordRequest payload) {
        String staffLoginId = payload.staffLoginId().trim().toUpperCase();
        userRepository.findByStaffLoginId(staffLoginId)
                .filter(user -> user.getRole() == UserRole.ADMIN && user.getSociety() != null)
                .ifPresent(admin -> {
                    if (!requestRepository.existsByAdminIdAndStatus(admin.getId(), AdminPasswordRequestStatus.PENDING)) {
                        requestRepository.save(new AdminPasswordRequest(admin, normalizeNote(payload.requestNote())));
                    }
                });
        return new AdminPasswordRequestSubmittedResponse(AdminPasswordRequestSubmittedResponse.GENERIC_MESSAGE);
    }

    @Transactional(readOnly = true)
    public List<AdminPasswordRequestResponse> list(AdminPasswordRequestStatus status) {
        List<AdminPasswordRequest> requests = status == null
                ? requestRepository.findAllByOrderByCreatedAtDesc()
                : requestRepository.findByStatusOrderByCreatedAtDesc(status);
        return requests.stream().map(AdminPasswordRequestResponse::from).toList();
    }

    @Transactional
    public AdminPasswordRequestActionResponse issueReset(Long requestId, Long reviewerId, String clientIp) {
        AdminPasswordRequest request = getPendingRequest(requestId);
        User reviewer = getReviewer(reviewerId);
        User admin = request.getAdmin();
        SocietyAdminResetResponse reset = platformService.resetSocietyAdminPassword(
                admin.getSociety().getId(), admin.getId(), reviewerId, clientIp);
        request.markResetIssued(reviewer);
        requestRepository.save(request);
        auditLogRepository.save(new PlatformAuditLog(reviewer, "ADMIN_PASSWORD_REQUEST_RESET_ISSUED",
                "ADMIN_PASSWORD_REQUEST", String.valueOf(requestId),
                "Issued existing one-time password reset invitation for " + admin.getStaffLoginId(), clientIp));
        return new AdminPasswordRequestActionResponse(AdminPasswordRequestResponse.from(request),
                "A single-use, expiring reset invitation was generated. Deliver it to the admin through a verified channel.", reset);
    }

    @Transactional
    public AdminPasswordRequestActionResponse reject(Long requestId, Long reviewerId, String reason, String clientIp) {
        AdminPasswordRequest request = getPendingRequest(requestId);
        User reviewer = getReviewer(reviewerId);
        request.reject(reviewer, reason.trim());
        requestRepository.save(request);
        auditLogRepository.save(new PlatformAuditLog(reviewer, "ADMIN_PASSWORD_REQUEST_REJECTED",
                "ADMIN_PASSWORD_REQUEST", String.valueOf(requestId),
                "Rejected password assistance request for " + request.getAdmin().getStaffLoginId(), clientIp));
        return new AdminPasswordRequestActionResponse(AdminPasswordRequestResponse.from(request),
                "Request rejected and recorded.", null);
    }

    private AdminPasswordRequest getPendingRequest(Long id) {
        AdminPasswordRequest request = requestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Password assistance request not found"));
        if (request.getStatus() != AdminPasswordRequestStatus.PENDING) {
            throw new IllegalStateException("Password assistance request has already been handled");
        }
        return request;
    }

    private User getReviewer(Long reviewerId) {
        User reviewer = userRepository.findById(reviewerId)
                .orElseThrow(() -> new ResourceNotFoundException("Platform owner not found"));
        if (reviewer.getRole() != UserRole.PLATFORM_SUPER_ADMIN) {
            throw new IllegalStateException("Only the Platform Owner can handle password assistance requests");
        }
        return reviewer;
    }

    private String normalizeNote(String note) {
        if (note == null || note.isBlank()) return null;
        return note.trim();
    }
}
