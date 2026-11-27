package com.nexdrop.security.auth.dto;

import com.nexdrop.domain.user.model.UserRole;
import jakarta.validation.constraints.NotBlank;

/**
 * Request payload for user authentication supporting phone numbers, Staff Login IDs, and role scoping.
 */
public record LoginRequest(
        String phoneNumber,
        String loginId,
        String loginIdentifier,
        @NotBlank(message = "Password is required")
        String password,
        Long societyId,
        UserRole expectedRole
) {
    public LoginRequest(String phoneNumber, String password, Long societyId) {
        this(phoneNumber, null, null, password, societyId, null);
    }

    public LoginRequest(String phoneNumber, String password, Long societyId, UserRole expectedRole) {
        this(phoneNumber, null, null, password, societyId, expectedRole);
    }

    public LoginRequest(String phoneNumber, String loginId, String password, Long societyId, UserRole expectedRole) {
        this(phoneNumber, loginId, null, password, societyId, expectedRole);
    }

    /**
     * Resolves the primary identifier (Staff Login ID / loginIdentifier takes precedence if supplied, otherwise phoneNumber).
     */
    public String resolveIdentifier() {
        if (loginIdentifier != null && !loginIdentifier.isBlank()) {
            return loginIdentifier.trim();
        }
        if (loginId != null && !loginId.isBlank()) {
            return loginId.trim();
        }
        if (phoneNumber != null && !phoneNumber.isBlank()) {
            return phoneNumber.trim();
        }
        return "";
    }
}
