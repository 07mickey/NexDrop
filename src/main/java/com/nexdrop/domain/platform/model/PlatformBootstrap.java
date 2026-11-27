package com.nexdrop.domain.platform.model;

import com.nexdrop.domain.user.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * Immutable bootstrap record ensuring initial PLATFORM_SUPER_ADMIN provisioning
 * occurs exactly once and cannot be re-opened.
 */
@Entity
@Table(name = "platform_bootstrap")
public class PlatformBootstrap {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bootstrap_key", nullable = false, unique = true, length = 64)
    private String bootstrapKey;

    @Column(name = "is_completed", nullable = false)
    private boolean isCompleted = false;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "super_admin_user_id")
    private User superAdminUser;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public PlatformBootstrap() {
    }

    public PlatformBootstrap(String bootstrapKey) {
        this.bootstrapKey = bootstrapKey;
        this.isCompleted = false;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (updatedAt == null) updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public void complete(User superAdmin) {
        this.isCompleted = true;
        this.completedAt = LocalDateTime.now();
        this.superAdminUser = superAdmin;
    }

    public Long getId() { return id; }
    public String getBootstrapKey() { return bootstrapKey; }
    public boolean isCompleted() { return isCompleted; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public User getSuperAdminUser() { return superAdminUser; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
