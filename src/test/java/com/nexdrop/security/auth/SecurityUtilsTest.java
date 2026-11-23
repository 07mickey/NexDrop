package com.nexdrop.security.auth;

import com.nexdrop.domain.user.model.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityUtilsTest {

    @Test
    @DisplayName("Fail-closed: requireRoles throws AccessDeniedException when principal is null")
    void requireRolesShouldThrowWhenPrincipalIsNull() {
        assertThatThrownBy(() -> SecurityUtils.requireRoles(null, UserRole.ADMIN, UserRole.RECEPTION))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Unauthenticated caller. Security principal is required.");
    }

    @Test
    @DisplayName("requireRoles passes when principal has one of the allowed roles")
    void requireRolesShouldPassWhenRoleMatches() {
        NexDropPrincipal admin = new NexDropPrincipal(1L, 10L, UserRole.ADMIN, null);
        assertThatCode(() -> SecurityUtils.requireRoles(admin, UserRole.ADMIN, UserRole.RECEPTION))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("requireRoles throws AccessDeniedException when principal lacks required role")
    void requireRolesShouldThrowWhenRoleMismatches() {
        NexDropPrincipal resident = new NexDropPrincipal(1L, 10L, UserRole.RESIDENT, null);
        assertThatThrownBy(() -> SecurityUtils.requireRoles(resident, UserRole.ADMIN, UserRole.RECEPTION))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Caller has role RESIDENT but requires one of");
    }

    @Test
    @DisplayName("Fail-closed: validateSocietyAccess throws AccessDeniedException when principal is null")
    void validateSocietyAccessShouldThrowWhenPrincipalIsNull() {
        assertThatThrownBy(() -> SecurityUtils.validateSocietyAccess(null, 10L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Unauthenticated caller. Security principal is required.");
    }

    @Test
    @DisplayName("validateSocietyAccess passes when principal society matches target society")
    void validateSocietyAccessShouldPassWhenSocietyMatches() {
        NexDropPrincipal principal = new NexDropPrincipal(1L, 10L, UserRole.ADMIN, null);
        assertThatCode(() -> SecurityUtils.validateSocietyAccess(principal, 10L))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("validateSocietyAccess throws AccessDeniedException when principal society differs")
    void validateSocietyAccessShouldThrowWhenSocietyDiffers() {
        NexDropPrincipal principal = new NexDropPrincipal(1L, 10L, UserRole.ADMIN, null);
        assertThatThrownBy(() -> SecurityUtils.validateSocietyAccess(principal, 20L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("cannot access resources of society 20");
    }

    @Test
    @DisplayName("Fail-closed: validateResidentOwnership throws AccessDeniedException when principal is null")
    void validateResidentOwnershipShouldThrowWhenPrincipalIsNull() {
        assertThatThrownBy(() -> SecurityUtils.validateResidentOwnership(null, 1L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Unauthenticated caller. Security principal is required.");
    }

    @Test
    @DisplayName("validateResidentOwnership passes when resident accesses their own resources")
    void validateResidentOwnershipShouldPassForOwnResources() {
        NexDropPrincipal resident = new NexDropPrincipal(100L, 10L, UserRole.RESIDENT, null);
        assertThatCode(() -> SecurityUtils.validateResidentOwnership(resident, 100L))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("validateResidentOwnership throws AccessDeniedException when resident accesses another user's resources")
    void validateResidentOwnershipShouldThrowForOtherResidentResources() {
        NexDropPrincipal resident = new NexDropPrincipal(100L, 10L, UserRole.RESIDENT, null);
        assertThatThrownBy(() -> SecurityUtils.validateResidentOwnership(resident, 200L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("cannot access resources belonging to user 200");
    }

    @Test
    @DisplayName("validateResidentOwnership passes for staff/admin even when targetResidentId differs")
    void validateResidentOwnershipShouldAllowNonResidentRoles() {
        NexDropPrincipal admin = new NexDropPrincipal(100L, 10L, UserRole.ADMIN, null);
        assertThatCode(() -> SecurityUtils.validateResidentOwnership(admin, 200L))
                .doesNotThrowAnyException();
    }
}

