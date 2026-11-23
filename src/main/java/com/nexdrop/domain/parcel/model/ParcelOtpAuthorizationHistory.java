package com.nexdrop.domain.parcel.model;

import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * Immutable audit trail recording state transitions, approvals, denials, revocations, and reveals.
 * NEVER stores the plaintext or ciphertext OTP.
 */
@Entity
@Table(
        name = "parcel_otp_authorization_history",
        indexes = {
                @Index(name = "idx_poah_auth", columnList = "authorization_id, created_at"),
                @Index(name = "idx_poah_parcel", columnList = "society_id, parcel_id, created_at")
        }
)
public class ParcelOtpAuthorizationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "authorization_id", nullable = false, updatable = false)
    private ParcelOtpAuthorization authorization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false, updatable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parcel_id", nullable = false, updatable = false)
    private Parcel parcel;

    @Column(name = "previous_status", length = 30)
    private String previousStatus;

    @Column(name = "new_status", nullable = false, length = 30)
    private String newStatus;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false, updatable = false)
    private User actor;

    @Column(name = "actor_role", nullable = false, length = 30)
    private String actorRole;

    @Column(name = "notes", length = 255)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public ParcelOtpAuthorizationHistory() {
    }

    public ParcelOtpAuthorizationHistory(
            ParcelOtpAuthorization authorization, Society society, Parcel parcel,
            String previousStatus, String newStatus, User actor, String actorRole, String notes) {
        this.authorization = authorization;
        this.society = society;
        this.parcel = parcel;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.actor = actor;
        this.actorRole = actorRole;
        this.notes = notes;
        this.createdAt = LocalDateTime.now();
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

    public ParcelOtpAuthorization getAuthorization() {
        return authorization;
    }

    public Society getSociety() {
        return society;
    }

    public Parcel getParcel() {
        return parcel;
    }

    public String getPreviousStatus() {
        return previousStatus;
    }

    public String getNewStatus() {
        return newStatus;
    }

    public User getActor() {
        return actor;
    }

    public String getActorRole() {
        return actorRole;
    }

    public String getNotes() {
        return notes;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
