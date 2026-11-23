package com.nexdrop.domain.delivery.model;

import com.nexdrop.domain.user.model.Society;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Recurring delivery windows with configurable capacity measured in apartment visits / bookings.
 * Maps to delivery_slots table in MySQL.
 */
@Entity
@Table(
        name = "delivery_slots",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_slot_society_time", columnNames = {"society_id", "slot_date", "start_time", "end_time"}),
                @UniqueConstraint(name = "uk_slot_society_id", columnNames = {"id", "society_id"})
        }
)
public class DeliverySlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @Column(name = "slot_date", nullable = false)
    private LocalDate slotDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "capacity_limit", nullable = false)
    private Integer capacityLimit;

    @Column(name = "booked_count", nullable = false)
    private Integer bookedCount = 0;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public DeliverySlot() {
    }

    public DeliverySlot(Society society, LocalDate slotDate, LocalTime startTime, LocalTime endTime, Integer capacityLimit) {
        this.society = society;
        this.slotDate = slotDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.capacityLimit = capacityLimit;
        this.bookedCount = 0;
        this.isActive = true;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (bookedCount == null) {
            bookedCount = 0;
        }
        if (isActive == null) {
            isActive = true;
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

    public LocalDate getSlotDate() {
        return slotDate;
    }

    public void setSlotDate(LocalDate slotDate) {
        this.slotDate = slotDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = endTime;
    }

    public Integer getCapacityLimit() {
        return capacityLimit;
    }

    public void setCapacityLimit(Integer capacityLimit) {
        this.capacityLimit = capacityLimit;
    }

    public Integer getBookedCount() {
        return bookedCount;
    }

    public void setBookedCount(Integer bookedCount) {
        this.bookedCount = bookedCount;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean active) {
        isActive = active;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public boolean hasAvailableCapacity() {
        return isActive && bookedCount != null && capacityLimit != null && bookedCount < capacityLimit;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DeliverySlot that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return DeliverySlot.class.hashCode();
    }

    @Override
    public String toString() {
        return "DeliverySlot{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", slotDate=" + slotDate +
                ", startTime=" + startTime +
                ", endTime=" + endTime +
                ", capacityLimit=" + capacityLimit +
                ", bookedCount=" + bookedCount +
                ", isActive=" + isActive +
                ", createdAt=" + createdAt +
                '}';
    }
}

