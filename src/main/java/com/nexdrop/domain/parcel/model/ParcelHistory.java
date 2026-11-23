package com.nexdrop.domain.parcel.model;

import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import java.time.LocalDateTime;

/**
 * Append-only immutable audit trail recording every state transition in parcel custody.
 * Maps to the parcel_history table in MySQL.
 * Protected at the ORM level via @Immutable and non-updatable column mappings.
 */
@Entity
@Immutable
@Table(name = "parcel_history")
public class ParcelHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false, updatable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parcel_id", nullable = false, updatable = false)
    private Parcel parcel;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 45, updatable = false)
    private ParcelStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 45, updatable = false)
    private ParcelStatus toStatus;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false, updatable = false)
    private User actor;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_role", nullable = false, length = 30, updatable = false)
    private UserRole actorRole;

    @Column(name = "action_description", nullable = false, length = 255, updatable = false)
    private String actionDescription;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public ParcelHistory() {
    }

    public ParcelHistory(Society society, Parcel parcel, ParcelStatus fromStatus, ParcelStatus toStatus,
                         User actor, UserRole actorRole, String actionDescription) {
        this.society = society;
        this.parcel = parcel;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.actor = actor;
        this.actorRole = actorRole;
        this.actionDescription = actionDescription;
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

    public Parcel getParcel() {
        return parcel;
    }

    public ParcelStatus getFromStatus() {
        return fromStatus;
    }

    public ParcelStatus getToStatus() {
        return toStatus;
    }

    public User getActor() {
        return actor;
    }

    public UserRole getActorRole() {
        return actorRole;
    }

    public String getActionDescription() {
        return actionDescription;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ParcelHistory that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return ParcelHistory.class.hashCode();
    }

    @Override
    public String toString() {
        return "ParcelHistory{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", parcelId=" + (parcel != null ? parcel.getId() : null) +
                ", fromStatus=" + fromStatus +
                ", toStatus=" + toStatus +
                ", actorId=" + (actor != null ? actor.getId() : null) +
                ", actorRole=" + actorRole +
                ", actionDescription='" + actionDescription + '\'' +
                ", createdAt=" + createdAt +
                '}';
    }
}
