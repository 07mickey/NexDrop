package com.nexdrop.domain.specialrequest.model;

import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.specialrequest.exception.InvalidSpecialRequestStateException;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "special_requests",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_sp_req_society_id", columnNames = {"id", "society_id"})
        },
        indexes = {
                @Index(name = "idx_sp_req_society_status", columnList = "society_id, status"),
                @Index(name = "idx_sp_req_resident", columnList = "society_id, resident_id, created_at"),
                @Index(name = "idx_sp_req_parcel", columnList = "society_id, parcel_id")
        }
)
public class SpecialRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resident_id", nullable = false)
    private User resident;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private ApartmentUnit unit;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parcel_id")
    private Parcel parcel;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 40)
    private SpecialRequestCategory category;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 20)
    private SpecialRequestPriority priority = SpecialRequestPriority.NORMAL;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SpecialRequestStatus status = SpecialRequestStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_staff_id")
    private User assignedStaff;

    @Column(name = "staff_notes", columnDefinition = "TEXT")
    private String staffNotes;

    @Column(name = "rejection_reason", length = 255)
    private String rejectionReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    public SpecialRequest() {
    }

    public SpecialRequest(Society society, User resident, ApartmentUnit unit, Parcel parcel,
                          SpecialRequestCategory category, String description, SpecialRequestPriority priority) {
        this.society = society;
        this.resident = resident;
        this.unit = unit;
        this.parcel = parcel;
        this.category = category;
        this.description = description;
        this.priority = priority != null ? priority : SpecialRequestPriority.NORMAL;
        this.status = SpecialRequestStatus.PENDING;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (status == null) status = SpecialRequestStatus.PENDING;
        if (priority == null) priority = SpecialRequestPriority.NORMAL;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public void accept(User staff, String notes) {
        if (this.status != SpecialRequestStatus.PENDING) {
            throw new InvalidSpecialRequestStateException("Cannot accept request in status: " + this.status);
        }
        this.status = SpecialRequestStatus.ACCEPTED;
        this.assignedStaff = staff;
        if (notes != null && !notes.isBlank()) {
            this.staffNotes = notes.trim();
        }
        this.updatedAt = LocalDateTime.now();
    }

    public void reject(User staff, String reason) {
        if (this.status != SpecialRequestStatus.PENDING) {
            throw new InvalidSpecialRequestStateException("Cannot reject request in status: " + this.status);
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A rejection reason is mandatory when declining a special request");
        }
        this.status = SpecialRequestStatus.REJECTED;
        this.assignedStaff = staff;
        this.rejectionReason = reason.trim();
        this.resolvedAt = LocalDateTime.now();
        this.updatedAt = this.resolvedAt;
    }

    public void markInProgress(User staff, String notes) {
        if (this.status != SpecialRequestStatus.ACCEPTED) {
            throw new InvalidSpecialRequestStateException("Cannot mark in progress from status: " + this.status + " (must be ACCEPTED first)");
        }
        this.status = SpecialRequestStatus.IN_PROGRESS;
        if (staff != null) {
            this.assignedStaff = staff;
        }
        if (notes != null && !notes.isBlank()) {
            this.staffNotes = (this.staffNotes != null ? this.staffNotes + "\n" : "") + notes.trim();
        }
        this.updatedAt = LocalDateTime.now();
    }

    public void complete(User staff, String notes) {
        if (this.status != SpecialRequestStatus.IN_PROGRESS && this.status != SpecialRequestStatus.ACCEPTED) {
            throw new InvalidSpecialRequestStateException("Cannot complete request from status: " + this.status + " (must be IN_PROGRESS or ACCEPTED)");
        }
        this.status = SpecialRequestStatus.COMPLETED;
        if (staff != null) {
            this.assignedStaff = staff;
        }
        if (notes != null && !notes.isBlank()) {
            this.staffNotes = (this.staffNotes != null ? this.staffNotes + "\n" : "") + notes.trim();
        }
        this.resolvedAt = LocalDateTime.now();
        this.updatedAt = this.resolvedAt;
    }

    public void cancel(User residentActor, String notes) {
        if (this.status != SpecialRequestStatus.PENDING && this.status != SpecialRequestStatus.ACCEPTED) {
            throw new InvalidSpecialRequestStateException("Cannot cancel request in terminal status: " + this.status);
        }
        this.status = SpecialRequestStatus.CANCELLED;
        if (notes != null && !notes.isBlank()) {
            this.staffNotes = (this.staffNotes != null ? this.staffNotes + "\n" : "") + "Cancelled by resident: " + notes.trim();
        }
        this.resolvedAt = LocalDateTime.now();
        this.updatedAt = this.resolvedAt;
    }

    // Getters and Setters
    public Long getId() { return id; }
    public Society getSociety() { return society; }
    public User getResident() { return resident; }
    public ApartmentUnit getUnit() { return unit; }
    public Parcel getParcel() { return parcel; }
    public SpecialRequestCategory getCategory() { return category; }
    public String getDescription() { return description; }
    public SpecialRequestPriority getPriority() { return priority; }
    public SpecialRequestStatus getStatus() { return status; }
    public User getAssignedStaff() { return assignedStaff; }
    public String getStaffNotes() { return staffNotes; }
    public String getRejectionReason() { return rejectionReason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public LocalDateTime getResolvedAt() { return resolvedAt; }
}
