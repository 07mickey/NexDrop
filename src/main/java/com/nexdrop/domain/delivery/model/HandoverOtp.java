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
 * Entity representing a secure resident Handover OTP credential.
 * Enforces single active OTP per booking via unique active_booking_id (C4 unified verification)
 * and active parent consistency (active_booking_id IS NULL OR active_booking_id = booking_id).
 */
@Entity
@Table(name = "handover_otps")
public class HandoverOtp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false, updatable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false, updatable = false)
    private DeliveryBooking booking;

    @Column(name = "active_booking_id")
    private Long activeBookingId;

    @Column(name = "otp_hash", nullable = false, length = 255)
    private String otpHash;

    @Column(name = "attempts_count", nullable = false)
    private Integer attemptsCount = 0;

    @Column(name = "max_attempts", nullable = false)
    private Integer maxAttempts = 3;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private HandoverOtpStatus status = HandoverOtpStatus.ACTIVE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_by_user_id")
    private User verifiedByUser;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public HandoverOtp() {
    }

    public HandoverOtp(Society society, DeliveryBooking booking, String otpHash, LocalDateTime expiresAt) {
        this.society = society;
        this.booking = booking;
        this.activeBookingId = booking != null ? booking.getId() : null;
        this.otpHash = otpHash;
        this.expiresAt = expiresAt;
        this.attemptsCount = 0;
        this.maxAttempts = 3;
        this.status = HandoverOtpStatus.ACTIVE;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public boolean isActive() {
        return status == HandoverOtpStatus.ACTIVE && activeBookingId != null;
    }

    public boolean isExpired(LocalDateTime now) {
        return expiresAt != null && now.isAfter(expiresAt);
    }

    public boolean isLocked() {
        return status == HandoverOtpStatus.LOCKED;
    }

    public void incrementAttempts() {
        this.attemptsCount = (this.attemptsCount == null ? 0 : this.attemptsCount) + 1;
    }

    public void lock() {
        this.status = HandoverOtpStatus.LOCKED;
        this.activeBookingId = null;
    }

    public void verify(User verifiedByUser, LocalDateTime verifiedAt) {
        this.status = HandoverOtpStatus.VERIFIED;
        this.activeBookingId = null;
        this.verifiedByUser = verifiedByUser;
        this.verifiedAt = verifiedAt != null ? verifiedAt : LocalDateTime.now();
    }

    public void expire() {
        this.status = HandoverOtpStatus.EXPIRED;
        this.activeBookingId = null;
    }

    public void supersede() {
        this.status = HandoverOtpStatus.SUPERSEDED;
        this.activeBookingId = null;
    }

    // Getters
    public Long getId() {
        return id;
    }

    public Society getSociety() {
        return society;
    }

    public DeliveryBooking getBooking() {
        return booking;
    }

    public Long getActiveBookingId() {
        return activeBookingId;
    }

    public String getOtpHash() {
        return otpHash;
    }

    public Integer getAttemptsCount() {
        return attemptsCount;
    }

    public Integer getMaxAttempts() {
        return maxAttempts;
    }

    public HandoverOtpStatus getStatus() {
        return status;
    }

    public User getVerifiedByUser() {
        return verifiedByUser;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    // Explicitly redact otpHash from toString to prevent credential leakage
    @Override
    public String toString() {
        return "HandoverOtp{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", bookingId=" + (booking != null ? booking.getId() : null) +
                ", activeBookingId=" + activeBookingId +
                ", attemptsCount=" + attemptsCount +
                ", maxAttempts=" + maxAttempts +
                ", status=" + status +
                ", verifiedByUserId=" + (verifiedByUser != null ? verifiedByUser.getId() : null) +
                ", verifiedAt=" + verifiedAt +
                ", expiresAt=" + expiresAt +
                ", createdAt=" + createdAt +
                '}';
    }
}

