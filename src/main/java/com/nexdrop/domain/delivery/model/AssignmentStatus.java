package com.nexdrop.domain.delivery.model;

/**
 * Lifecycle status of a delivery runner assignment.
 * Maps to delivery_assignments.status in MySQL.
 */
public enum AssignmentStatus {
    ASSIGNED,
    ACCEPTED,
    COMPLETED,
    REASSIGNED
}

