package com.nexdrop.domain.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectAdminPasswordRequest(
        @NotBlank @Size(max = 500) String reason
) { }
