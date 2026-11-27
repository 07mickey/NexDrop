package com.nexdrop.domain.user.model;

/**
 * User roles within NexDrop gated apartment community.
 * Corresponds to the role column in the users database table.
 */
public enum UserRole {
    RESIDENT,
    RECEPTION,
    RUNNER,
    ADMIN,
    PLATFORM_SUPER_ADMIN
}

