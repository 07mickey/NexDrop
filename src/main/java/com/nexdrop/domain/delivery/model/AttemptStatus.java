package com.nexdrop.domain.delivery.model;

/**
 * Outcome status of a doorstep delivery attempt visit.
 * Maps to delivery_attempts.attempt_status in MySQL.
 */
public enum AttemptStatus {
    SUCCESSFUL_HANDOVER,
    PARTIAL_HANDOVER,
    RESIDENT_UNAVAILABLE,
    INCORRECT_OTP_LIMIT,
    RESIDENT_REFUSED
}

