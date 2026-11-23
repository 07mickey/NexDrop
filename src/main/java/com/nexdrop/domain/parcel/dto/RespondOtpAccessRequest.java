package com.nexdrop.domain.parcel.dto;

import jakarta.validation.constraints.Size;

public record RespondOtpAccessRequest(
        @Size(max = 255, message = "notes must not exceed 255 characters")
        String notes
) {
}
