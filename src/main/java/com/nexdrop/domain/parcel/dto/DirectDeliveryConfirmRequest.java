package com.nexdrop.domain.parcel.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Command/Request for resident to confirm direct in-person receipt from courier.
 */
public record DirectDeliveryConfirmRequest(
        @NotNull(message = "societyId is required")
        Long societyId,

        @NotNull(message = "residentId is required")
        Long residentId,

        String notes
) {
}

