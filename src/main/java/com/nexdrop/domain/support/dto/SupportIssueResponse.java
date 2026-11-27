package com.nexdrop.domain.support.dto;

import com.nexdrop.domain.support.model.SupportIssue;
import com.nexdrop.domain.support.model.SupportIssueCategory;
import com.nexdrop.domain.support.model.SupportIssuePriority;
import com.nexdrop.domain.support.model.SupportIssueStatus;

import java.time.LocalDateTime;
import java.util.List;

public record SupportIssueResponse(
        Long id,
        String referenceNumber,
        Long societyId,
        String societyName,
        Long reportedById,
        String reportedByName,
        String reportedByEmail,
        String title,
        String description,
        SupportIssueCategory category,
        SupportIssuePriority priority,
        SupportIssueStatus status,
        String attachmentPath,
        String attachmentFilename,
        String resolutionNotes,
        LocalDateTime resolvedAt,
        Long resolvedById,
        String resolvedByName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<SupportMessageResponse> messages
) {
    public static SupportIssueResponse fromEntity(SupportIssue issue, List<SupportMessageResponse> messages) {
        return new SupportIssueResponse(
                issue.getId(),
                issue.getReferenceNumber(),
                issue.getSociety() != null ? issue.getSociety().getId() : null,
                issue.getSociety() != null ? issue.getSociety().getName() : "Unknown",
                issue.getReportedBy() != null ? issue.getReportedBy().getId() : null,
                issue.getReportedBy() != null ? issue.getReportedBy().getFullName() : "Unknown",
                issue.getReportedBy() != null ? issue.getReportedBy().getEmail() : null,
                issue.getTitle(),
                issue.getDescription(),
                issue.getCategory(),
                issue.getPriority(),
                issue.getStatus(),
                issue.getAttachmentPath(),
                issue.getAttachmentFilename(),
                issue.getResolutionNotes(),
                issue.getResolvedAt(),
                issue.getResolvedBy() != null ? issue.getResolvedBy().getId() : null,
                issue.getResolvedBy() != null ? issue.getResolvedBy().getFullName() : null,
                issue.getCreatedAt(),
                issue.getUpdatedAt(),
                messages
        );
    }
}
