package com.nexdrop.domain.delegation.model;

/**
 * Outcome status for an attempt to access/decrypt a delegated courier OTP.
 * Maps to access_outcome column in otp_access_logs table.
 */
public enum OtpAccessOutcome {
    INITIAL_SUCCESS,
    IDEMPOTENT_RETRY,
    REJECTED_ALREADY_ACCESSED,
    REJECTED_UNAUTHORIZED_STAFF,
    REJECTED_WINDOW_EXPIRED
}

