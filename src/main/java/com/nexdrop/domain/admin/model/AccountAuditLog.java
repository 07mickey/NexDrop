package com.nexdrop.domain.admin.model;

import com.nexdrop.domain.user.model.Society;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Immutable audit log entity for user and staff account operations.
 * Strictly avoids logging passwords, password hashes, or activation tokens.
 */
@Entity
@Table(
        name = "account_audit_logs",
        indexes = {
                @Index(name = "idx_account_audit_target", columnList = "target_user_id"),
                @Index(name = "idx_account_audit_society", columnList = "society_id, action")
        }
)
public class AccountAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @Column(name = "target_user_id")
    private Long targetUserId;

    @Column(name = "actor_user_id")
    private Long actorUserId;

    @Column(name = "action", nullable = false, length = 50)
    private String action;

    @Column(name = "role", length = 30)
    private String role;

    @Column(name = "details", length = 500)
    private String details;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public AccountAuditLog() {
    }

    public AccountAuditLog(Society society, Long targetUserId, Long actorUserId,
                           String action, String role, String details, String ipAddress) {
        this.society = society;
        this.targetUserId = targetUserId;
        this.actorUserId = actorUserId;
        this.action = action;
        this.role = role;
        this.details = details;
        this.ipAddress = ipAddress;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Society getSociety() {
        return society;
    }

    public Long getTargetUserId() {
        return targetUserId;
    }

    public Long getActorUserId() {
        return actorUserId;
    }

    public String getAction() {
        return action;
    }

    public String getRole() {
        return role;
    }

    public String getDetails() {
        return details;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
