package com.nexdrop.domain.delegation.dto;

import com.nexdrop.domain.delegation.model.CourierOtpStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "Decrypted shopping delivery OTP recovered by authorized front desk staff for gate intake")
public record RecoverCourierOtpResponse(
    Long parcelId,
    String plainOtp,
    String shoppingPlatform,
    CourierOtpStatus status,
    LocalDateTime accessedAt,
    String staffName
) {}
