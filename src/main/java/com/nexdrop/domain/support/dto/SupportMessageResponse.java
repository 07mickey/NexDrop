package com.nexdrop.domain.support.dto;

import com.nexdrop.domain.support.model.SupportIssueMessage;

import java.time.LocalDateTime;

public record SupportMessageResponse(
        Long id,
        Long issueId,
        Long senderId,
        String senderName,
        String senderRole,
        String message,
        boolean isInternalNote,
        String attachmentPath,
        String attachmentFilename,
        LocalDateTime createdAt
) {
    public static SupportMessageResponse fromEntity(SupportIssueMessage msg) {
        return new SupportMessageResponse(
                msg.getId(),
                msg.getIssue().getId(),
                msg.getSender().getId(),
                msg.getSender().getFullName(),
                msg.getSenderRole(),
                msg.getMessage(),
                msg.isInternalNote(),
                msg.getAttachmentPath(),
                msg.getAttachmentFilename(),
                msg.getCreatedAt()
        );
    }
}
