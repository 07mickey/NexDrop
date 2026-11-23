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
        String phoneNumber
) implements Principal {

    public NexDropPrincipal {
        if (userId == null) {
            throw new IllegalArgumentException("userId must not be null");
        }
        if (societyId == null) {
            throw new IllegalArgumentException("societyId must not be null");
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

