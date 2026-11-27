package com.nexdrop.security.auth;

import com.nexdrop.domain.user.model.UserRole;
import java.security.Principal;

/**
 * Security Principal representing the authenticated NexDrop caller.
 * Binds the caller's tenant society boundary, identity, and role to the Spring SecurityContext.
 */
public record NexDropPrincipal(
        Long userId,
        Long societyId,
        UserRole role,
        String phoneNumber,
        java.time.Instant issuedAt,
        String passwordFingerprint
) implements Principal {

    public NexDropPrincipal(Long userId, Long societyId, UserRole role, String phoneNumber) {
        this(userId, societyId, role, phoneNumber, null, null);
    }

    public NexDropPrincipal(Long userId, Long societyId, UserRole role, String phoneNumber, java.time.Instant issuedAt) {
        this(userId, societyId, role, phoneNumber, issuedAt, null);
    }

    public NexDropPrincipal {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        if (societyId == null && role != UserRole.PLATFORM_SUPER_ADMIN) {
            throw new IllegalArgumentException("societyId must not be null for role " + role);
        }
        if (role == null) {
            throw new IllegalArgumentException("role must not be null");
        }
    }

    @Override
    public String getName() {
        return String.valueOf(userId);
    }
}

