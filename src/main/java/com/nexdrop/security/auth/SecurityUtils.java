package com.nexdrop.security.auth;

import com.nexdrop.domain.user.model.UserRole;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Arrays;

/**
 * Security utilities to resolve authenticated caller identity and enforce role & society boundaries.
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    /**
     * Retrieves the authenticated NexDropPrincipal from the Spring SecurityContext, or null if unauthenticated.
     */
    public static NexDropPrincipal getCurrentPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof NexDropPrincipal principal) {
            return principal;
        }
        return null;
    }

    /**
     * Enforces that the authenticated caller belongs to the target society.
     * Prevents cross-society data leakage even for administrative users.
     */
    public static void validateSocietyAccess(NexDropPrincipal principal, Long targetSocietyId) {
        if (principal == null) {
            throw new AccessDeniedException("Access denied: Unauthenticated caller. Security principal is required.");
        }
        if (principal.role() == UserRole.PLATFORM_SUPER_ADMIN) {
            return;
        }
        if (principal.societyId() == null || (targetSocietyId != null && !principal.societyId().equals(targetSocietyId))) {
            throw new AccessDeniedException("Access denied: Caller from society " + principal.societyId()
                    + " cannot access resources of society " + targetSocietyId);
        }
    }

    /**
     * Enforces that a resident caller only accesses their own resources.
     */
    public static void validateResidentOwnership(NexDropPrincipal principal, Long targetResidentId) {
        if (principal == null) {
            throw new AccessDeniedException("Access denied: Unauthenticated caller. Security principal is required.");
        }
        if (principal.role() == UserRole.RESIDENT && targetResidentId != null
                && !principal.userId().equals(targetResidentId)) {
            throw new AccessDeniedException("Access denied: Resident " + principal.userId()
                    + " cannot access resources belonging to user " + targetResidentId);
        }
    }

    /**
     * Enforces that the caller has at least one of the permitted roles.
     */
    public static void requireRoles(NexDropPrincipal principal, UserRole... allowedRoles) {
        if (principal == null) {
            throw new AccessDeniedException("Access denied: Unauthenticated caller. Security principal is required.");
        }
        for (UserRole allowed : allowedRoles) {
            if (principal.role() == allowed) {
                return;
            }
        }
        throw new AccessDeniedException("Access denied: Caller has role " + principal.role()
                + " but requires one of " + Arrays.toString(allowedRoles));
    }
}

