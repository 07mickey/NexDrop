package com.nexdrop.domain.support.dto;

import com.nexdrop.domain.support.model.SupportIssueStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateSupportIssueStatusRequest(
        @NotNull(message = "Status cannot be null")
        SupportIssueStatus status
) {
}
