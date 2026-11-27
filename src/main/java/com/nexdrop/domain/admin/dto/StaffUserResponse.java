package com.nexdrop.domain.admin.dto;

import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import java.time.LocalDateTime;

/**
 * Representation of staff members (Reception, Runner, Admin) for administration and directory management.
 */
public record StaffUserResponse(
        Long id,
        Long societyId,
        String fullName,
        String phoneNumber,
        String email,
        UserRole role,
        boolean isActive,
        LocalDateTime createdAt,
        String staffLoginId
) {
    public StaffUserResponse(Long id, Long societyId, String fullName, String phoneNumber,
                             String email, UserRole role, boolean isActive, LocalDateTime createdAt) {
        this(id, societyId, fullName, phoneNumber, email, role, isActive, createdAt, null);
    }

    public static StaffUserResponse fromEntity(User user) {
        return new StaffUserResponse(
                user.getId(),
                user.getSociety().getId(),
                user.getFullName(),
                user.getPhoneNumber(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getCreatedAt(),
                user.getStaffLoginId()
        );
    }
}
