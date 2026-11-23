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
import java.time.LocalDateTime;

/**
 * Detailed doorstep delivery visit audit log bound to runner assignment (C8).
 * Represents an immutable historical audit record of a physical delivery attempt.
 * Maps to delivery_attempts table in MySQL.
 */
@Entity
@Table(name = "delivery_attempts")
public class DeliveryAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false, updatable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false, updatable = false)
    private DeliveryBooking booking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignment_id", nullable = false, updatable = false)
    private DeliveryAssignment assignment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "runner_id", nullable = false, updatable = false)
    private User runner;

    @Column(name = "attempt_number", nullable = false, updatable = false)
    private Integer attemptNumber = 1;

    @Enumerated(EnumType.STRING)
    @Column(name = "attempt_status", nullable = false, length = 35, updatable = false)
    private AttemptStatus attemptStatus;

    @Column(name = "runner_notes", columnDefinition = "TEXT", updatable = false)
    private String runnerNotes;

    @Column(name = "attempt_timestamp", nullable = false, updatable = false)
    private LocalDateTime attemptTimestamp;

    public DeliveryAttempt() {
    }

    public DeliveryAttempt(Society society, DeliveryBooking booking, DeliveryAssignment assignment,
                           User runner, Integer attemptNumber, AttemptStatus attemptStatus, String runnerNotes) {
        this.society = society;
        this.booking = booking;
        this.assignment = assignment;
        this.runner = runner;
        this.attemptNumber = attemptNumber != null ? attemptNumber : 1;
        this.attemptStatus = attemptStatus;
        this.runnerNotes = runnerNotes;
        validateC8Invariant();
    }

    @PrePersist
    protected void onCreate() {
        if (attemptTimestamp == null) {
            attemptTimestamp = LocalDateTime.now();
        }
        if (attemptNumber == null) {
            attemptNumber = 1;
        }
        validateC8Invariant();
    }

    private void validateC8Invariant() {
        if (assignment != null) {
            if (booking != null && assignment.getBooking() != null
                    && !assignment.getBooking().getId().equals(booking.getId())) {
                throw new IllegalStateException("Delivery attempt booking must match assigned booking (C8 invariant)");
            }
            if (runner != null && assignment.getRunner() != null
                    && !assignment.getRunner().getId().equals(runner.getId())) {
                throw new IllegalStateException("Delivery attempt runner must match assigned runner (C8 invariant)");
            }
            if (society != null && assignment.getSociety() != null
                    && !assignment.getSociety().getId().equals(society.getId())) {
                throw new IllegalStateException("Delivery attempt society must match assigned society (C8 invariant)");
            }
        }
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

    public DeliveryBooking getBooking() {
        return booking;
    }

    public DeliveryAssignment getAssignment() {
        return assignment;
    }

    public User getRunner() {
        return runner;
    }

    public Integer getAttemptNumber() {
        return attemptNumber;
    }

    public AttemptStatus getAttemptStatus() {
        return attemptStatus;
    }

    public String getRunnerNotes() {
        return runnerNotes;
    }

    public LocalDateTime getAttemptTimestamp() {
        return attemptTimestamp;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DeliveryAttempt that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return DeliveryAttempt.class.hashCode();
    }

    @Override
    public String toString() {
        return "DeliveryAttempt{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", bookingId=" + (booking != null ? booking.getId() : null) +
                ", assignmentId=" + (assignment != null ? assignment.getId() : null) +
                ", runnerId=" + (runner != null ? runner.getId() : null) +
                ", attemptNumber=" + attemptNumber +
                ", attemptStatus=" + attemptStatus +
                ", attemptTimestamp=" + attemptTimestamp +
                '}';
    }
}

