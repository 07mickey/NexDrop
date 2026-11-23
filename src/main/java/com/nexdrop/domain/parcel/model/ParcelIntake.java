package com.nexdrop.domain.parcel.model;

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
 * Physical reception check-in event establishing building custody.
 * Maps to the parcel_intakes table in MySQL.
 */
@Entity
@Table(
        name = "parcel_intakes",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_intake_parcel_society", columnNames = {"id", "parcel_id", "society_id"}),
                @UniqueConstraint(name = "uk_intake_society_id", columnNames = {"id", "society_id"})
        }
)
public class ParcelIntake {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parcel_id", nullable = false)
    private Parcel parcel;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false)
    private User staff;

    @Enumerated(EnumType.STRING)
    @Column(name = "intake_type", nullable = false, length = 30)
    private IntakeType intakeType = IntakeType.INITIAL_RECEIPT;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition_status", nullable = false, length = 30)
    private PackageCondition conditionStatus;

    @Column(name = "holding_rack", nullable = false, length = 50)
    private String holdingRack;

    @Column(name = "staff_notes", columnDefinition = "TEXT")
    private String staffNotes;

    @Column(name = "intake_timestamp", nullable = false, updatable = false)
    private LocalDateTime intakeTimestamp;

    public ParcelIntake() {
    }

    public ParcelIntake(Society society, Parcel parcel, User staff, IntakeType intakeType,
                        PackageCondition conditionStatus, String holdingRack) {
        this.society = society;
        this.parcel = parcel;
        this.staff = staff;
        this.intakeType = intakeType;
        this.conditionStatus = conditionStatus;
        this.holdingRack = holdingRack;
    }

    @PrePersist
    protected void onCreate() {
        if (intakeTimestamp == null) {
            intakeTimestamp = LocalDateTime.now();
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

    public void setSociety(Society society) {
        this.society = society;
    }

    public Parcel getParcel() {
        return parcel;
    }

    public void setParcel(Parcel parcel) {
        this.parcel = parcel;
    }

    public User getStaff() {
        return staff;
    }

    public void setStaff(User staff) {
        this.staff = staff;
    }

    public IntakeType getIntakeType() {
        return intakeType;
    }

    public void setIntakeType(IntakeType intakeType) {
        this.intakeType = intakeType;
    }

    public PackageCondition getConditionStatus() {
        return conditionStatus;
    }

    public void setConditionStatus(PackageCondition conditionStatus) {
        this.conditionStatus = conditionStatus;
    }

    public String getHoldingRack() {
        return holdingRack;
    }

    public void setHoldingRack(String holdingRack) {
        this.holdingRack = holdingRack;
    }

    public String getStaffNotes() {
        return staffNotes;
    }

    public void setStaffNotes(String staffNotes) {
        this.staffNotes = staffNotes;
    }

    public LocalDateTime getIntakeTimestamp() {
        return intakeTimestamp;
    }

    public void setIntakeTimestamp(LocalDateTime intakeTimestamp) {
        this.intakeTimestamp = intakeTimestamp;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ParcelIntake that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return ParcelIntake.class.hashCode();
    }

    @Override
    public String toString() {
        return "ParcelIntake{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", parcelId=" + (parcel != null ? parcel.getId() : null) +
                ", staffId=" + (staff != null ? staff.getId() : null) +
                ", intakeType=" + intakeType +
                ", conditionStatus=" + conditionStatus +
                ", holdingRack='" + holdingRack + '\'' +
                ", intakeTimestamp=" + intakeTimestamp +
                '}';
    }
}

