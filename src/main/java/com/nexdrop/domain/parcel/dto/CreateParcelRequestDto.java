package com.nexdrop.domain.parcel.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Command DTO for a resident to register an upcoming expected parcel.
 * Allows specifying whether front desk requires delivery OTP, and encrypts it safely.
 */
public record CreateParcelRequestDto(
        Long societyId,

        Long residentId,

        Long unitId,

        @NotBlank(message = "courierPartner is required")
        @Size(max = 60, message = "courierPartner must not exceed 60 characters")
        String courierPartner,

        @NotBlank(message = "itemDescription is required")
        @Size(max = 200, message = "itemDescription must not exceed 200 characters")
        String itemDescription,

        @Size(max = 64, message = "trackingNumber must not exceed 64 characters")
        String trackingNumber,

        LocalDate expectedDate,

        @Size(max = 500, message = "deliveryInstructions must not exceed 500 characters")
        String deliveryInstructions,

        Boolean isOtpRequired,

        @Size(max = 20, message = "otpValue must not exceed 20 characters")
        String otpValue
) {
    public CreateParcelRequestDto {
        if (isOtpRequired == null) {
            isOtpRequired = false;
        }
    }
}
