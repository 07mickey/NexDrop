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
        UserRole role,
        Boolean unitVerified,
        String staffLoginId,
        Boolean mustChangePassword,
        String societyStatus
) {
    public UserProfileResponse(Long id, Long societyId, String societyName, Long unitId,
                               String unitNumber, String phoneNumber, String email,
                               String fullName, UserRole role) {
        this(id, societyId, societyName, unitId, unitNumber, phoneNumber, email, fullName, role, true, null, false, null);
    }

    public UserProfileResponse(Long id, Long societyId, String societyName, Long unitId,
                               String unitNumber, String phoneNumber, String email,
                               String fullName, UserRole role, Boolean unitVerified) {
        this(id, societyId, societyName, unitId, unitNumber, phoneNumber, email, fullName, role, unitVerified, null, false, null);
    }

    public UserProfileResponse(Long id, Long societyId, String societyName, Long unitId,
                               String unitNumber, String phoneNumber, String email,
                               String fullName, UserRole role, Boolean unitVerified, String staffLoginId) {
        this(id, societyId, societyName, unitId, unitNumber, phoneNumber, email, fullName, role, unitVerified, staffLoginId, false, null);
    }

    public static UserProfileResponse fromUser(User user) {
        if (user == null) {
            return null;
        }
        return new UserProfileResponse(
                user.getId(),
                user.getSociety() != null ? user.getSociety().getId() : null,
                user.getSociety() != null ? user.getSociety().getName() : "NexDrop Platform",
                user.getUnit() != null ? user.getUnit().getId() : null,
                user.getUnit() != null ? user.getUnit().getUnitNumber() : null,
                user.getPhoneNumber(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.isUnitVerified(),
                user.getStaffLoginId(),
                user.isMustChangePassword(),
                user.getSociety() != null && user.getSociety().getStatus() != null ? user.getSociety().getStatus().name() : null
        );
    }
}
