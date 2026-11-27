package com.nexdrop.domain.support.dto;

import com.nexdrop.domain.support.model.SupportIssueCategory;
import com.nexdrop.domain.support.model.SupportIssuePriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateSupportIssueRequest(
        @NotBlank(message = "Issue title is required")
        @Size(max = 200, message = "Title must not exceed 200 characters")
        String title,

        @NotBlank(message = "Description is required")
        String description,

        SupportIssueCategory category,

        SupportIssuePriority priority,

        String attachmentFilename,

        String attachmentBase64
) {
}
