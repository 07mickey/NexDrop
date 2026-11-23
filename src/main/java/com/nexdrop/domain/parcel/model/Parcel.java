package com.nexdrop.domain.parcel.model;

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
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Central package entity tracking delivery restrictions and custody lifecycle.
 * Maps to the parcels table in MySQL.
 */
@Entity
@Table(
        name = "parcels",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_parcel_society_id", columnNames = {"id", "society_id"}),
                @UniqueConstraint(name = "uk_parcel_society_unit", columnNames = {"id", "society_id", "unit_id"})
        },
        indexes = {
                @Index(name = "idx_parcels_society_courier_tracking", columnList = "society_id, courier_partner, tracking_number"),
                @Index(name = "idx_parcels_unit_status", columnList = "society_id, unit_id, status")
        }
)
public class Parcel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private ApartmentUnit unit;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resident_id", nullable = false)
    private User resident;

    @Column(name = "tracking_number", nullable = false, length = 64)
    private String trackingNumber;

    @Column(name = "courier_partner", nullable = false, length = 60)
    private String courierPartner;

    @Column(name = "vendor_name", length = 100)
    private String vendorName;

    @Column(name = "item_description", length = 200)
    private String itemDescription;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_restriction", nullable = false, length = 30)
    private DeliveryRestriction deliveryRestriction = DeliveryRestriction.STANDARD;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 45)
    private ParcelStatus status = ParcelStatus.EXPECTED;

    @Column(name = "holding_location", length = 50)
    private String holdingLocation;

    @Column(name = "is_otp_required", nullable = false)
    private Boolean isOtpRequired = false;

    @Column(name = "delivery_instructions", length = 500)
    private String deliveryInstructions;

    @Column(name = "encrypted_otp", length = 255)
    private String encryptedOtp;

    @Column(name = "initialization_vector", length = 64)
    private String initializationVector;

    @Column(name = "auth_tag", length = 64)
    private String authTag;

    @Column(name = "key_version")
    private Integer keyVersion = 1;

    @Column(name = "initial_reveal_consumed", nullable = false)
    private Boolean initialRevealConsumed = false;

    @Column(name = "initial_revealed_at")
    private LocalDateTime initialRevealedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "initial_revealed_by_staff_id")
    private User initialRevealedByStaff;

    @Column(name = "expected_date")
    private LocalDate expectedDate;

    @Column(name = "received_at")
    private LocalDateTime receivedAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Parcel() {
    }

    public Parcel(Society society, ApartmentUnit unit, User resident, String trackingNumber, String courierPartner) {
        this.society = society;
        this.unit = unit;
        this.resident = resident;
        this.trackingNumber = trackingNumber;
        this.courierPartner = courierPartner;
        this.deliveryRestriction = DeliveryRestriction.STANDARD;
        this.status = ParcelStatus.EXPECTED;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (updatedAt == null) {
            updatedAt = LocalDateTime.now();
        }
        if (isOtpRequired == null) {
            isOtpRequired = false;
        }
        if (initialRevealConsumed == null) {
            initialRevealConsumed = false;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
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

    public String getTrackingNumber() {
        return trackingNumber;
    }

    public void setTrackingNumber(String trackingNumber) {
        this.trackingNumber = trackingNumber;
    }

    public String getCourierPartner() {
        return courierPartner;
    }

    public void setCourierPartner(String courierPartner) {
        this.courierPartner = courierPartner;
    }

    public String getVendorName() {
        return vendorName;
    }

    public void setVendorName(String vendorName) {
        this.vendorName = vendorName;
    }

    public String getItemDescription() {
        return itemDescription;
    }

    public void setItemDescription(String itemDescription) {
        this.itemDescription = itemDescription;
    }

    public DeliveryRestriction getDeliveryRestriction() {
        return deliveryRestriction;
    }

    public void setDeliveryRestriction(DeliveryRestriction deliveryRestriction) {
        this.deliveryRestriction = deliveryRestriction;
    }

    public ParcelStatus getStatus() {
        return status;
    }

    public void setStatus(ParcelStatus status) {
        this.status = status;
    }

    public String getHoldingLocation() {
        return holdingLocation;
    }

    public void setHoldingLocation(String holdingLocation) {
        this.holdingLocation = holdingLocation;
    }

    public LocalDate getExpectedDate() {
        return expectedDate;
    }

    public void setExpectedDate(LocalDate expectedDate) {
        this.expectedDate = expectedDate;
    }

    public LocalDateTime getReceivedAt() {
        return receivedAt;
    }

    public void setReceivedAt(LocalDateTime receivedAt) {
        this.receivedAt = receivedAt;
    }

    public LocalDateTime getDeliveredAt() {
        return deliveredAt;
    }

    public void setDeliveredAt(LocalDateTime deliveredAt) {
        this.deliveredAt = deliveredAt;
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

    public Boolean getIsOtpRequired() {
        return isOtpRequired != null ? isOtpRequired : false;
    }

    public void setIsOtpRequired(Boolean isOtpRequired) {
        this.isOtpRequired = isOtpRequired != null ? isOtpRequired : false;
    }

    public String getDeliveryInstructions() {
        return deliveryInstructions;
    }

    public void setDeliveryInstructions(String deliveryInstructions) {
        this.deliveryInstructions = deliveryInstructions;
    }

    public String getEncryptedOtp() {
        return encryptedOtp;
    }

    public void setEncryptedOtp(String encryptedOtp) {
        this.encryptedOtp = encryptedOtp;
    }

    public String getInitializationVector() {
        return initializationVector;
    }

    public void setInitializationVector(String initializationVector) {
        this.initializationVector = initializationVector;
    }

    public String getAuthTag() {
        return authTag;
    }

    public void setAuthTag(String authTag) {
        this.authTag = authTag;
    }

    public Integer getKeyVersion() {
        return keyVersion;
    }

    public void setKeyVersion(Integer keyVersion) {
        this.keyVersion = keyVersion;
    }

    public Boolean getInitialRevealConsumed() {
        return initialRevealConsumed != null ? initialRevealConsumed : false;
    }

    public void setInitialRevealConsumed(Boolean initialRevealConsumed) {
        this.initialRevealConsumed = initialRevealConsumed != null ? initialRevealConsumed : false;
    }

    public LocalDateTime getInitialRevealedAt() {
        return initialRevealedAt;
    }

    public void setInitialRevealedAt(LocalDateTime initialRevealedAt) {
        this.initialRevealedAt = initialRevealedAt;
    }

    public User getInitialRevealedByStaff() {
        return initialRevealedByStaff;
    }

    public void setInitialRevealedByStaff(User initialRevealedByStaff) {
        this.initialRevealedByStaff = initialRevealedByStaff;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Parcel that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return Parcel.class.hashCode();
    }

    @Override
    public String toString() {
        return "Parcel{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", unitId=" + (unit != null ? unit.getId() : null) +
                ", residentId=" + (resident != null ? resident.getId() : null) +
                ", trackingNumber='" + trackingNumber + '\'' +
                ", courierPartner='" + courierPartner + '\'' +
                ", vendorName='" + vendorName + '\'' +
                ", deliveryRestriction=" + deliveryRestriction +
                ", status=" + status +
                ", holdingLocation='" + holdingLocation + '\'' +
                ", expectedDate=" + expectedDate +
                ", receivedAt=" + receivedAt +
                ", deliveredAt=" + deliveredAt +
                ", createdAt=" + createdAt +
                ", updatedAt=" + updatedAt +
                '}';
    }
}

