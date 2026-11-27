package com.nexdrop.domain.support.dto;

import jakarta.validation.constraints.NotBlank;

public record AddSupportMessageRequest(
        @NotBlank(message = "Message content is required")
        String message,

        boolean isInternalNote,

        String attachmentFilename,

        String attachmentBase64
) {
}
