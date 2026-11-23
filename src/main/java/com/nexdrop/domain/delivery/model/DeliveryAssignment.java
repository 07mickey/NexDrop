package com.nexdrop.domain.delivery.model;

import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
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
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

/**
 * Runner assignment history per doorstep delivery booking (C8).
 * Maps to delivery_assignments table in MySQL.
 */
@Entity
@Table(
        name = "delivery_assignments",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_assignment_booking_runner", columnNames = {"id", "booking_id", "runner_id", "society_id"}),
                @UniqueConstraint(name = "uk_assignment_id_booking", columnNames = {"id", "booking_id", "society_id"}),
                @UniqueConstraint(name = "uk_assignment_society_id", columnNames = {"id", "society_id"})
        }
)
public class DeliveryAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private DeliveryBooking booking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "runner_id", nullable = false)
    private User runner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assigned_by_user_id", nullable = false)
    private User assignedByUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private AssignmentStatus status = AssignmentStatus.ASSIGNED;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private LocalDateTime assignedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    public DeliveryAssignment() {
    }

    public DeliveryAssignment(Society society, DeliveryBooking booking, User runner, User assignedByUser) {
        this.society = society;
        this.booking = booking;
        this.runner = runner;
        this.assignedByUser = assignedByUser;
        this.status = AssignmentStatus.ASSIGNED;
    }

    @PrePersist
    protected void onCreate() {
        if (assignedAt == null) {
            assignedAt = LocalDateTime.now();
        }
        if (status == null) {
            status = AssignmentStatus.ASSIGNED;
        }
    }

    public void complete() {
        this.status = AssignmentStatus.COMPLETED;
        this.completedAt = LocalDateTime.now();
    }

    public void reassign() {
        this.status = AssignmentStatus.REASSIGNED;
        this.completedAt = LocalDateTime.now();
    }

    public boolean isActive() {
        return status == AssignmentStatus.ASSIGNED || status == AssignmentStatus.ACCEPTED;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Society getSociety() {
        return society;
    }

    public void setSociety(Society society) {
        this.society = society;
    }

    public DeliveryBooking getBooking() {
        return booking;
    }

    public void setBooking(DeliveryBooking booking) {
        this.booking = booking;
    }

    public User getRunner() {
        return runner;
    }

    public void setRunner(User runner) {
        this.runner = runner;
    }

    public User getAssignedByUser() {
        return assignedByUser;
    }

    public void setAssignedByUser(User assignedByUser) {
        this.assignedByUser = assignedByUser;
    }

    public AssignmentStatus getStatus() {
        return status;
    }

    public void setStatus(AssignmentStatus status) {
        this.status = status;
    }

    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }

    public void setAssignedAt(LocalDateTime assignedAt) {
        this.assignedAt = assignedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DeliveryAssignment that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return DeliveryAssignment.class.hashCode();
    }

    @Override
    public String toString() {
        return "DeliveryAssignment{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", bookingId=" + (booking != null ? booking.getId() : null) +
                ", runnerId=" + (runner != null ? runner.getId() : null) +
                ", assignedByUserId=" + (assignedByUser != null ? assignedByUser.getId() : null) +
                ", status=" + status +
                ", assignedAt=" + assignedAt +
                ", completedAt=" + completedAt +
                '}';
    }
}

