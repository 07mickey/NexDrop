package com.nexdrop.domain.platform.dto;

import com.nexdrop.domain.user.model.SocietyStatus;
import java.time.LocalDateTime;

public record PlatformSocietyResponse(
        Long id,
        String name,
        String code,
        String address,
        String city,
        String state,
        String pincode,
        boolean isActive,
        LocalDateTime suspendedAt,
        String suspensionReason,
        LocalDateTime createdAt,
        long totalUsers,
        long totalResidents,
        long totalStaff,
        SocietyStatus status,
        String rejectionReason,
        LocalDateTime rejectedAt,
        LocalDateTime approvedAt,
        String adminName,
        String adminEmail,
        String adminPhone,
        String adminStaffLoginId,
        String adminStatus
) {
    public PlatformSocietyResponse(
            Long id,
            String name,
            String code,
            String address,
            String city,
            String state,
            String pincode,
            boolean isActive,
            LocalDateTime suspendedAt,
            String suspensionReason,
            LocalDateTime createdAt,
            long totalUsers,
            long totalResidents,
            long totalStaff
    ) {
        this(id, name, code, address, city, state, pincode, isActive, suspendedAt, suspensionReason,
                createdAt, totalUsers, totalResidents, totalStaff,
                isActive ? SocietyStatus.APPROVED : SocietyStatus.SUSPENDED,
                null, null, null, null, null, null, null, null);
    }
}
