package com.nexdrop.domain.support.model;

import com.nexdrop.domain.user.model.User;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "support_issue_messages")
public class SupportIssueMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "issue_id", nullable = false)
    private SupportIssue issue;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_user_id", nullable = false)
    private User sender;

    @Column(name = "sender_role", nullable = false, length = 40)
    private String senderRole;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "is_internal_note", nullable = false)
    private boolean isInternalNote = false;

    @Column(name = "attachment_path", length = 500)
    private String attachmentPath;

    @Column(name = "attachment_filename", length = 255)
    private String attachmentFilename;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public SupportIssueMessage() {}

    public SupportIssueMessage(SupportIssue issue, User sender, String senderRole, String message,
                               boolean isInternalNote, String attachmentPath, String attachmentFilename) {
        this.issue = issue;
        this.sender = sender;
        this.senderRole = senderRole;
        this.message = message;
        this.isInternalNote = isInternalNote;
        this.attachmentPath = attachmentPath;
        this.attachmentFilename = attachmentFilename;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public SupportIssue getIssue() { return issue; }
    public User getSender() { return sender; }
    public String getSenderRole() { return senderRole; }
    public String getMessage() { return message; }
    public boolean isInternalNote() { return isInternalNote; }
    public String getAttachmentPath() { return attachmentPath; }
    public String getAttachmentFilename() { return attachmentFilename; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
