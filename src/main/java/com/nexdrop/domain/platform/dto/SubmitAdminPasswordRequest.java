package com.nexdrop.domain.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubmitAdminPasswordRequest(
        @NotBlank @Size(max = 32) String staffLoginId,
        @Size(max = 500) String requestNote
) { }
