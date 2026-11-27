package com.nexdrop.domain.support.model;

import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "support_issues")
public class SupportIssue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reference_number", nullable = false, unique = true, length = 32)
    private String referenceNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reported_by_user_id", nullable = false)
    private User reportedBy;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private SupportIssueCategory category = SupportIssueCategory.GENERAL;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SupportIssuePriority priority = SupportIssuePriority.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SupportIssueStatus status = SupportIssueStatus.OPEN;

    @Column(name = "attachment_path", length = 500)
    private String attachmentPath;

    @Column(name = "attachment_filename", length = 255)
    private String attachmentFilename;

    @Column(name = "resolution_notes", columnDefinition = "TEXT")
    private String resolutionNotes;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resolved_by_user_id")
    private User resolvedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public SupportIssue() {}

    public SupportIssue(String referenceNumber, Society society, User reportedBy, String title,
                        String description, SupportIssueCategory category, SupportIssuePriority priority,
                        String attachmentPath, String attachmentFilename) {
        this.referenceNumber = referenceNumber;
        this.society = society;
        this.reportedBy = reportedBy;
        this.title = title;
        this.description = description;
        this.category = category != null ? category : SupportIssueCategory.GENERAL;
        this.priority = priority != null ? priority : SupportIssuePriority.MEDIUM;
        this.status = SupportIssueStatus.OPEN;
        this.attachmentPath = attachmentPath;
        this.attachmentFilename = attachmentFilename;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public void updateStatus(SupportIssueStatus newStatus) {
        this.status = newStatus;
    }

    public void resolve(User resolver, String notes) {
        this.status = SupportIssueStatus.RESOLVED;
        this.resolvedBy = resolver;
        this.resolutionNotes = notes;
        this.resolvedAt = LocalDateTime.now();
    }

    public void reopen() {
        this.status = SupportIssueStatus.IN_PROGRESS;
    }

    public Long getId() { return id; }
    public String getReferenceNumber() { return referenceNumber; }
    public Society getSociety() { return society; }
    public User getReportedBy() { return reportedBy; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public SupportIssueCategory getCategory() { return category; }
    public SupportIssuePriority getPriority() { return priority; }
    public SupportIssueStatus getStatus() { return status; }
    public String getAttachmentPath() { return attachmentPath; }
    public String getAttachmentFilename() { return attachmentFilename; }
    public String getResolutionNotes() { return resolutionNotes; }
    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public User getResolvedBy() { return resolvedBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    public void setCategory(SupportIssueCategory category) { this.category = category; }
    public void setPriority(SupportIssuePriority priority) { this.priority = priority; }
    public void setAttachmentPath(String attachmentPath) { this.attachmentPath = attachmentPath; }
    public void setAttachmentFilename(String attachmentFilename) { this.attachmentFilename = attachmentFilename; }
}
