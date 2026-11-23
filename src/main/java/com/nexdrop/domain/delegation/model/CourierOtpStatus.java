package com.nexdrop.domain.delegation.model;

/**
 * Lifecycle status of a courier OTP delegation.
 * Maps to status column in courier_otp_delegations table.
 */
public enum CourierOtpStatus {
    PENDING,
    ACCESSED,
    EXPIRED,
    REVOKED
}

