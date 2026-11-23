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
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import java.time.LocalDateTime;

/**
 * Immutable audit log recording every attempt to view/recover a delegated courier OTP.
 * Maps to otp_access_logs table.
 * Enforces C3 invariant: references exact same delegation, parcel, and society.
 * Protected at ORM level via @Immutable and non-updatable column mappings.
 */
@Entity
@Immutable
@Table(name = "otp_access_logs")
public class OtpAccessLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false, updatable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "delegation_id", nullable = false, updatable = false)
    private CourierOtpDelegation delegation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parcel_id", nullable = false, updatable = false)
    private Parcel parcel;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false, updatable = false)
    private User staff;

    @Column(name = "idempotency_key_hash", nullable = false, length = 64, updatable = false)
    private String idempotencyKeyHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_outcome", nullable = false, length = 35, updatable = false)
    private OtpAccessOutcome accessOutcome;

    @Column(name = "terminal_device_id", length = 64, updatable = false)
    private String terminalDeviceId;

    @Column(name = "accessed_at", nullable = false, updatable = false)
    private LocalDateTime accessedAt;

    public OtpAccessLog() {
    }

    public OtpAccessLog(Society society, CourierOtpDelegation delegation, Parcel parcel,
                        User staff, String idempotencyKeyHash, OtpAccessOutcome accessOutcome,
                        String terminalDeviceId) {
        this.society = society;
        this.delegation = delegation;
        this.parcel = parcel;
        this.staff = staff;
        this.idempotencyKeyHash = idempotencyKeyHash;
        this.accessOutcome = accessOutcome;
        this.terminalDeviceId = terminalDeviceId;
    }

    @PrePersist
    protected void onCreate() {
        if (accessedAt == null) {
            accessedAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Society getSociety() {
        return society;
    }

    public CourierOtpDelegation getDelegation() {
        return delegation;
    }

    public Parcel getParcel() {
        return parcel;
    }

    public User getStaff() {
        return staff;
    }

    public String getIdempotencyKeyHash() {
        return idempotencyKeyHash;
    }

    public OtpAccessOutcome getAccessOutcome() {
        return accessOutcome;
    }

    public String getTerminalDeviceId() {
        return terminalDeviceId;
    }

    public LocalDateTime getAccessedAt() {
        return accessedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof OtpAccessLog that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return OtpAccessLog.class.hashCode();
    }

    @Override
    public String toString() {
        return "OtpAccessLog{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", delegationId=" + (delegation != null ? delegation.getId() : null) +
                ", parcelId=" + (parcel != null ? parcel.getId() : null) +
                ", staffId=" + (staff != null ? staff.getId() : null) +
                ", idempotencyKeyHash='" + idempotencyKeyHash + '\'' +
                ", accessOutcome=" + accessOutcome +
                ", terminalDeviceId='" + terminalDeviceId + '\'' +
                ", accessedAt=" + accessedAt +
                '}';
    }
}

