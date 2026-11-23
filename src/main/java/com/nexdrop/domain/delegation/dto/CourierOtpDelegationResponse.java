package com.nexdrop.domain.delegation.dto;

import com.nexdrop.domain.delegation.model.CourierOtpStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "Status of resident-delegated shopping delivery OTP")
public record CourierOtpDelegationResponse(
    Long id,
    Long parcelId,
    Long societyId,
    CourierOtpStatus status,
    String shoppingPlatform,
    LocalDateTime firstAccessedAt,
    LocalDateTime createdAt
) {}
