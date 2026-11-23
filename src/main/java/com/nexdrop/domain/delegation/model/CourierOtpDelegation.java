package com.nexdrop.domain.delegation.model;

import com.nexdrop.domain.parcel.model.Parcel;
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
import java.time.LocalDateTime;

/**
 * Entity representing an encrypted courier OTP delegated by a resident for a parcel.
 * Enforces C2 invariant: at most one active delegation per parcel (unique active_parcel_id)
 * and parent consistency (active_parcel_id IS NULL OR active_parcel_id = parcel_id).
 */
@Entity
@Table(name = "courier_otp_delegations")
public class CourierOtpDelegation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false, updatable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parcel_id", nullable = false, updatable = false)
    private Parcel parcel;

    @Column(name = "active_parcel_id")
    private Long activeParcelId;

    @Column(name = "encrypted_otp", nullable = false, length = 255)
    private String encryptedOtp;

    @Column(name = "initialization_vector", nullable = false, length = 64)
    private String initializationVector;

    @Column(name = "auth_tag", nullable = false, length = 64)
    private String authTag;

    @Column(name = "key_version", nullable = false)
    private Integer keyVersion = 1;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CourierOtpStatus status = CourierOtpStatus.PENDING;

    @Column(name = "first_accessed_at")
    private LocalDateTime firstAccessedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "first_accessed_by_staff_id")
    private User firstAccessedByStaff;

    @Column(name = "recovery_expires_at")
    private LocalDateTime recoveryExpiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public CourierOtpDelegation() {
    }

    public CourierOtpDelegation(Society society, Parcel parcel, String encryptedOtp,
                               String initializationVector, String authTag, Integer keyVersion) {
        this.society = society;
        this.parcel = parcel;
        this.activeParcelId = parcel != null ? parcel.getId() : null;
        this.encryptedOtp = encryptedOtp;
        this.initializationVector = initializationVector;
        this.authTag = authTag;
        this.keyVersion = keyVersion != null ? keyVersion : 1;
        this.status = CourierOtpStatus.PENDING;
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
        if (keyVersion == null) {
            keyVersion = 1;
        }
        if (status == null) {
            status = CourierOtpStatus.PENDING;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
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

    public Long getActiveParcelId() {
        return activeParcelId;
    }

    public void setActiveParcelId(Long activeParcelId) {
        this.activeParcelId = activeParcelId;
    }

    public void activate() {
        this.activeParcelId = parcel != null ? parcel.getId() : null;
    }

    public void deactivate(CourierOtpStatus newStatus) {
        this.activeParcelId = null;
        this.status = newStatus;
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

    public CourierOtpStatus getStatus() {
        return status;
    }

    public void setStatus(CourierOtpStatus status) {
        this.status = status;
    }

    public LocalDateTime getFirstAccessedAt() {
        return firstAccessedAt;
    }

    public void setFirstAccessedAt(LocalDateTime firstAccessedAt) {
        this.firstAccessedAt = firstAccessedAt;
    }

    public User getFirstAccessedByStaff() {
        return firstAccessedByStaff;
    }

    public void setFirstAccessedByStaff(User firstAccessedByStaff) {
        this.firstAccessedByStaff = firstAccessedByStaff;
    }

    public LocalDateTime getRecoveryExpiresAt() {
        return recoveryExpiresAt;
    }

    public void setRecoveryExpiresAt(LocalDateTime recoveryExpiresAt) {
        this.recoveryExpiresAt = recoveryExpiresAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CourierOtpDelegation that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return CourierOtpDelegation.class.hashCode();
    }

    @Override
    public String toString() {
        return "CourierOtpDelegation{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", parcelId=" + (parcel != null ? parcel.getId() : null) +
                ", activeParcelId=" + activeParcelId +
                ", keyVersion=" + keyVersion +
                ", status=" + status +
                ", firstAccessedAt=" + firstAccessedAt +
                ", firstAccessedByStaffId=" + (firstAccessedByStaff != null ? firstAccessedByStaff.getId() : null) +
                ", recoveryExpiresAt=" + recoveryExpiresAt +
                ", createdAt=" + createdAt +
                ", updatedAt=" + updatedAt +
                '}';
    }
}

