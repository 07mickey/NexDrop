package com.nexdrop.domain.delivery.model;

import com.nexdrop.domain.user.model.ApartmentUnit;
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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

/**
 * Delivery reservations for an apartment flat (doorstep or self-pickup).
 * Enforces C5 invariant (idempotency key & slot independence) and C6 transaction boundaries.
 * Maps to delivery_bookings table in MySQL.
 */
@Entity
@Table(
        name = "delivery_bookings",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_booking_resident_idempotency", columnNames = {"society_id", "resident_id", "idempotency_key_hash"}),
                @UniqueConstraint(name = "uk_booking_society_unit", columnNames = {"id", "society_id", "unit_id"}),
                @UniqueConstraint(name = "uk_booking_society_id", columnNames = {"id", "society_id"})
        }
)
public class DeliveryBooking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slot_id")
    private DeliverySlot slot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private ApartmentUnit unit;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resident_id", nullable = false)
    private User resident;

    @Enumerated(EnumType.STRING)
    @Column(name = "booking_type", nullable = false, length = 25)
    private BookingType bookingType = BookingType.DOORSTEP_DELIVERY;

    @Column(name = "idempotency_key_hash", nullable = false, length = 64)
    private String idempotencyKeyHash;

    @Column(name = "request_payload_hash", nullable = false, length = 64)
    private String requestPayloadHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private BookingStatus status = BookingStatus.CONFIRMED;

    @Column(name = "delivery_notes", columnDefinition = "TEXT")
    private String deliveryNotes;

    @Column(name = "dispatched_at")
    private LocalDateTime dispatchedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public DeliveryBooking() {
    }

    public DeliveryBooking(Society society, DeliverySlot slot, ApartmentUnit unit, User resident,
                           BookingType bookingType, String idempotencyKeyHash, String requestPayloadHash) {
        this.society = society;
        this.slot = slot;
        this.unit = unit;
        this.resident = resident;
        this.bookingType = bookingType != null ? bookingType : BookingType.DOORSTEP_DELIVERY;
        this.idempotencyKeyHash = idempotencyKeyHash;
        this.requestPayloadHash = requestPayloadHash;
        this.status = BookingStatus.CONFIRMED;
        validateBookingTypeSlotInvariant();
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (status == null) {
            status = BookingStatus.CONFIRMED;
        }
        if (bookingType == null) {
            bookingType = BookingType.DOORSTEP_DELIVERY;
        }
        validateBookingTypeSlotInvariant();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
        validateBookingTypeSlotInvariant();
    }

    private void validateBookingTypeSlotInvariant() {
        if (bookingType == BookingType.DOORSTEP_DELIVERY && slot == null) {
            throw new IllegalStateException("DOORSTEP_DELIVERY requires a non-null delivery slot (chk_booking_type_slot)");
        }
        if (bookingType == BookingType.SELF_PICKUP && slot != null) {
            throw new IllegalStateException("SELF_PICKUP requires slot_id to be null (chk_booking_type_slot)");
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

    public DeliverySlot getSlot() {
        return slot;
    }

    public void setSlot(DeliverySlot slot) {
        this.slot = slot;
    }

    public ApartmentUnit getUnit() {
        return unit;
    }

    public void setUnit(ApartmentUnit unit) {
        this.unit = unit;
    }

    public User getResident() {
        return resident;
    }

    public void setResident(User resident) {
        this.resident = resident;
    }

    public BookingType getBookingType() {
        return bookingType;
    }

    public void setBookingType(BookingType bookingType) {
        this.bookingType = bookingType;
    }

    public String getIdempotencyKeyHash() {
        return idempotencyKeyHash;
    }

    public void setIdempotencyKeyHash(String idempotencyKeyHash) {
        this.idempotencyKeyHash = idempotencyKeyHash;
    }

    public String getRequestPayloadHash() {
        return requestPayloadHash;
    }

    public void setRequestPayloadHash(String requestPayloadHash) {
        this.requestPayloadHash = requestPayloadHash;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public void setStatus(BookingStatus status) {
        this.status = status;
    }

    public String getDeliveryNotes() {
        return deliveryNotes;
    }

    public void setDeliveryNotes(String deliveryNotes) {
        this.deliveryNotes = deliveryNotes;
    }

    public LocalDateTime getDispatchedAt() {
        return dispatchedAt;
    }

    public void setDispatchedAt(LocalDateTime dispatchedAt) {
        this.dispatchedAt = dispatchedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof DeliveryBooking that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return DeliveryBooking.class.hashCode();
    }

    @Override
    public String toString() {
        return "DeliveryBooking{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", slotId=" + (slot != null ? slot.getId() : null) +
                ", unitId=" + (unit != null ? unit.getId() : null) +
                ", residentId=" + (resident != null ? resident.getId() : null) +
                ", bookingType=" + bookingType +
                ", idempotencyKeyHash='" + idempotencyKeyHash + '\'' +
                ", requestPayloadHash='" + requestPayloadHash + '\'' +
                ", status=" + status +
                ", createdAt=" + createdAt +
                ", updatedAt=" + updatedAt +
                '}';
    }
}

