package com.nexdrop.domain.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SuspendSocietyRequest(
        @NotBlank(message = "Suspension reason is required")
        @Size(max = 500, message = "Suspension reason must not exceed 500 characters")
        String reason
) {
}
