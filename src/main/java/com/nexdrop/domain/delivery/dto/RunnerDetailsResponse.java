package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.user.model.User;

/**
 * Response representing an eligible delivery runner.
 */
public record RunnerDetailsResponse(
        Long id,
        String fullName,
        String phoneNumber,
        String email,
        boolean isActive
) {
    public static RunnerDetailsResponse fromEntity(User user) {
        if (user == null) {
            return null;
        }
        return new RunnerDetailsResponse(
                user.getId(),
                user.getFullName(),
                user.getPhoneNumber(),
                user.getEmail(),
                user.isActive()
        );
    }
}
