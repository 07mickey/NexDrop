package com.nexdrop.domain.platform.dto;

import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import java.time.LocalDateTime;

public record SocietyUserResponse(
        Long id,
        Long societyId,
        String fullName,
        String phoneNumber,
        String email,
        UserRole role,
        String staffLoginId,
        boolean isActive,
        boolean unitVerified,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static SocietyUserResponse fromEntity(User user) {
        return new SocietyUserResponse(
                user.getId(),
                user.getSociety() != null ? user.getSociety().getId() : null,
                user.getFullName(),
                user.getPhoneNumber(),
                user.getEmail(),
                user.getRole(),
                user.getStaffLoginId(),
                user.isActive(),
                user.isUnitVerified(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}

