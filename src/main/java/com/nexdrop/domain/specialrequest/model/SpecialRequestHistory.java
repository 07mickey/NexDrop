package com.nexdrop.domain.specialrequest.model;

import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "special_request_history",
        indexes = {
                @Index(name = "idx_srh_request", columnList = "special_request_id, created_at")
        }
)
public class SpecialRequestHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "special_request_id", nullable = false)
    private SpecialRequest specialRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 30)
    private SpecialRequestStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 30)
    private SpecialRequestStatus newStatus;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false)
    private User actor;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_role", nullable = false, length = 30)
    private UserRole actorRole;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public SpecialRequestHistory() {
    }

    public SpecialRequestHistory(SpecialRequest specialRequest, Society society,
                                 SpecialRequestStatus previousStatus, SpecialRequestStatus newStatus,
                                 User actor, UserRole actorRole, String notes) {
        this.specialRequest = specialRequest;
        this.society = society;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.actor = actor;
        this.actorRole = actorRole;
        this.notes = notes;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public SpecialRequest getSpecialRequest() { return specialRequest; }
    public Society getSociety() { return society; }
    public SpecialRequestStatus getPreviousStatus() { return previousStatus; }
    public SpecialRequestStatus getNewStatus() { return newStatus; }
    public User getActor() { return actor; }
    public UserRole getActorRole() { return actorRole; }
    public String getNotes() { return notes; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
