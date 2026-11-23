package com.nexdrop.security.auth.dto;

import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;

/**
 * Public profile response representation of an authenticated user.
 */
public record UserProfileResponse(
        Long id,
        Long societyId,
        String societyName,
        Long unitId,
        String unitNumber,
        String phoneNumber,
        String email,
        String fullName,
        UserRole role
) {
    public static UserProfileResponse fromUser(User user) {
        if (user == null) {
            return null;
        }
        return new UserProfileResponse(
                user.getId(),
                user.getSociety().getId(),
                user.getSociety().getName(),
                user.getUnit() != null ? user.getUnit().getId() : null,
                user.getUnit() != null ? user.getUnit().getUnitNumber() : null,
                user.getPhoneNumber(),
                user.getEmail(),
                user.getFullName(),
                user.getRole()
        );
    }
}

