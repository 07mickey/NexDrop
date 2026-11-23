package com.nexdrop.domain.parcel.model;

/**
 * State machine enum for resident-controlled one-time OTP authorizations.
 */
public enum OtpAuthorizationStatus {
    /**
     * Reception staff has requested OTP access; pending resident decision.
     */
    REQUESTED,

    /**
     * Resident has approved OTP access; reception staff may reveal the OTP once before expiry.
     */
    APPROVED,

    /**
     * Resident denied reception staff's access request.
     */
    DENIED,

    /**
     * Resident revoked a previously approved authorization before it was consumed.
     */
    REVOKED,

    /**
     * Reception staff revealed the OTP; grant is permanently consumed and cannot be reused.
     */
    CONSUMED,

    /**
     * Grant expired before being revealed.
     */
    EXPIRED
}
