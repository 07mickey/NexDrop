package com.nexdrop.domain.delegation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to delegate shopping platform courier OTP for gate reception intake")
public record DelegateCourierOtpRequest(
    @Schema(description = "Shopping platform courier OTP passcode (Amazon, Flipkart, Myntra, etc.)", example = "849201")
    @NotBlank(message = "Courier OTP passcode is required")
    @Size(min = 4, max = 8, message = "Courier OTP must be between 4 and 8 digits")
    @Pattern(regexp = "^[0-9A-Za-z]+$", message = "Courier OTP must be alphanumeric")
    String courierOtp,

    @Schema(description = "Shopping platform / carrier name (e.g. Amazon, Flipkart, Myntra, Meesho, Ajio, Other)", example = "Amazon")
    String shoppingPlatform
) {}
