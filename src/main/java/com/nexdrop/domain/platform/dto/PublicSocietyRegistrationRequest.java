package com.nexdrop.domain.platform.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PublicSocietyRegistrationRequest(
        @NotBlank(message = "Apartment / Society name is required")
        @Size(max = 120, message = "Society name must not exceed 120 characters")
        String societyName,

        @NotBlank(message = "Complete address is required")
        @Size(max = 255, message = "Address must not exceed 255 characters")
        String address,

        @NotBlank(message = "City is required")
        @Size(max = 60, message = "City must not exceed 60 characters")
        String city,

        @NotBlank(message = "State is required")
        @Size(max = 60, message = "State must not exceed 60 characters")
        String state,

        @NotBlank(message = "PIN code is required")
        @Pattern(regexp = "^[0-9]{5,10}$", message = "PIN code must contain 5-10 numeric digits")
        String pincode,

        @NotBlank(message = "Representative full name is required")
        @Size(max = 100, message = "Representative name must not exceed 100 characters")
        String applicantName,

        @NotBlank(message = "Representative phone number is required")
        @Pattern(regexp = "^\\+?[0-9]{10,15}$", message = "Phone number must be a valid E.164 format (+919876543210 or 10-15 digits)")
        String applicantPhone,

        @NotBlank(message = "Representative email is required")
        @Email(message = "Must be a valid email address")
        @Size(max = 100, message = "Email must not exceed 100 characters")
        String applicantEmail,

        Integer unitCount,

        @Size(max = 500, message = "Notes must not exceed 500 characters")
        String additionalNotes
) {
}
