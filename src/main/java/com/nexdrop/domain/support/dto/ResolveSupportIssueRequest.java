package com.nexdrop.domain.support.dto;

import jakarta.validation.constraints.NotBlank;

public record ResolveSupportIssueRequest(
        @NotBlank(message = "Resolution notes are required")
        String resolutionNotes
) {
}
