package com.nexdrop.domain.platform.dto;

import com.nexdrop.domain.platform.model.AdminPasswordRequest;
import com.nexdrop.domain.platform.model.AdminPasswordRequestStatus;
import java.time.LocalDateTime;

public record AdminPasswordRequestResponse(
        Long id,
        String staffLoginId,
        String adminName,
        String societyName,
        String requestNote,
        AdminPasswordRequestStatus status,
        LocalDateTime createdAt,
        LocalDateTime reviewedAt,
        String reviewedBy,
        String rejectionReason
) {
    public static AdminPasswordRequestResponse from(AdminPasswordRequest request) {
        var admin = request.getAdmin();
        return new AdminPasswordRequestResponse(
                request.getId(), admin.getStaffLoginId(), admin.getFullName(), admin.getSociety().getName(),
                request.getRequestNote(), request.getStatus(), request.getCreatedAt(), request.getReviewedAt(),
                request.getReviewedBy() == null ? null : request.getReviewedBy().getFullName(),
                request.getRejectionReason());
    }
}
