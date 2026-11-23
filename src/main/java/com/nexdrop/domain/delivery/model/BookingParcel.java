package com.nexdrop.domain.delivery.model;

import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Society;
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
 * Association entity bundling parcels to bookings with flat match & active invariant (C7).
 * Maps to booking_parcels table in MySQL.
 */
@Entity
@Table(
        name = "booking_parcels",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_active_booking_parcel", columnNames = {"active_parcel_id"})
        }
)
public class BookingParcel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private DeliveryBooking booking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parcel_id", nullable = false)
    private Parcel parcel;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private ApartmentUnit unit;

    @Column(name = "active_parcel_id")
    private Long activeParcelId;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_delivery_status", nullable = false, length = 30)
    private ItemDeliveryStatus itemDeliveryStatus = ItemDeliveryStatus.PENDING;

    @Column(name = "outcome_notes", length = 255)
    private String outcomeNotes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public BookingParcel() {
    }

    public BookingParcel(DeliveryBooking booking, Parcel parcel, Society society, ApartmentUnit unit) {
        this.booking = booking;
        this.parcel = parcel;
        this.society = society;
        this.unit = unit;
        this.activeParcelId = parcel != null ? parcel.getId() : null;
        this.itemDeliveryStatus = ItemDeliveryStatus.PENDING;
        validateC7Invariants();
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
        if (itemDeliveryStatus == null) {
            itemDeliveryStatus = ItemDeliveryStatus.PENDING;
        }
        validateC7Invariants();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
        validateC7Invariants();
    }

    private void validateC7Invariants() {
        // chk_booking_parcel_active CHECK: active_parcel_id IS NULL OR active_parcel_id = parcel_id
        if (activeParcelId != null && parcel != null && parcel.getId() != null && !activeParcelId.equals(parcel.getId())) {
            throw new IllegalStateException("activeParcelId must be null or match parcel.getId() (chk_booking_parcel_active)");
        }
        // Flat match verification: booking and parcel must belong to the exact same society and unit
        if (booking != null && parcel != null) {
            if (booking.getSociety() != null && parcel.getSociety() != null
                    && !booking.getSociety().getId().equals(parcel.getSociety().getId())) {
                throw new IllegalStateException("Booking and parcel must belong to the same society (C7 multi-tenant boundary)");
            }
            if (booking.getUnit() != null && parcel.getUnit() != null
                    && !booking.getUnit().getId().equals(parcel.getUnit().getId())) {
                throw new IllegalStateException("Booking and parcel must belong to the same apartment unit (C7 flat match invariant)");
            }
        }
    }

    public void deactivate() {
        this.activeParcelId = null;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public DeliveryBooking getBooking() {
        return booking;
    }

    public void setBooking(DeliveryBooking booking) {
        this.booking = booking;
    }

    public Parcel getParcel() {
        return parcel;
    }

    public void setParcel(Parcel parcel) {
        this.parcel = parcel;
        if (this.activeParcelId != null && parcel != null) {
            this.activeParcelId = parcel.getId();
        }
    }

    public Society getSociety() {
        return society;
    }

    public void setSociety(Society society) {
        this.society = society;
    }

    public ApartmentUnit getUnit() {
        return unit;
    }

    public void setUnit(ApartmentUnit unit) {
        this.unit = unit;
    }

    public Long getActiveParcelId() {
        return activeParcelId;
    }

    public void setActiveParcelId(Long activeParcelId) {
        this.activeParcelId = activeParcelId;
    }

    public ItemDeliveryStatus getItemDeliveryStatus() {
        return itemDeliveryStatus;
    }

    public void setItemDeliveryStatus(ItemDeliveryStatus itemDeliveryStatus) {
        this.itemDeliveryStatus = itemDeliveryStatus;
    }

    public String getOutcomeNotes() {
        return outcomeNotes;
    }

    public void setOutcomeNotes(String outcomeNotes) {
        this.outcomeNotes = outcomeNotes;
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
        if (!(o instanceof BookingParcel that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return BookingParcel.class.hashCode();
    }

    @Override
    public String toString() {
        return "BookingParcel{" +
                "id=" + id +
                ", bookingId=" + (booking != null ? booking.getId() : null) +
                ", parcelId=" + (parcel != null ? parcel.getId() : null) +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", unitId=" + (unit != null ? unit.getId() : null) +
                ", activeParcelId=" + activeParcelId +
                ", itemDeliveryStatus=" + itemDeliveryStatus +
                ", outcomeNotes='" + outcomeNotes + '\'' +
                ", createdAt=" + createdAt +
                ", updatedAt=" + updatedAt +
                '}';
    }
}

