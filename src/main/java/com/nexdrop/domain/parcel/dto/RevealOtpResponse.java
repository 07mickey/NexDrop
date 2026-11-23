package com.nexdrop.domain.parcel.dto;

import java.time.LocalDateTime;

/**
 * Ephemeral response DTO containing the single-use decrypted delivery OTP.
 * Returned ONLY ONCE upon atomic consumption. Never logged or persisted.
 */
public record RevealOtpResponse(
        Long parcelId,
        String trackingNumber,
        String courierPartner,
        String plainOtp,
        LocalDateTime consumedAt,
        String revealedByStaffName
) {
}
