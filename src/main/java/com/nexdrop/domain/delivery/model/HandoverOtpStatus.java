package com.nexdrop.domain.delivery.model;

/**
 * Status lifecycle of a resident handover OTP credential.
 * Enforces C4 unified verification lifecycle across doorstep delivery and reception self-pickup.
 */
public enum HandoverOtpStatus {
    ACTIVE,
    VERIFIED,
    EXPIRED,
    LOCKED,
    SUPERSEDED
}

