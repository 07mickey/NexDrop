package com.nexdrop.domain.parcel.model;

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
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * Uploaded package photograph metadata tied to parcel and optionally intake.
 * Maps to the parcel_photos table in MySQL.
 */
@Entity
@Table(name = "parcel_photos")
public class ParcelPhoto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parcel_id", nullable = false)
    private Parcel parcel;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "intake_id", nullable = true)
    private ParcelIntake intake;

    @Enumerated(EnumType.STRING)
    @Column(name = "photo_type", nullable = false, length = 30)
    private PhotoType photoType = PhotoType.INTAKE_CONDITION;

    @Column(name = "storage_path", nullable = false, length = 255)
    private String storagePath;

    @Column(name = "original_filename", nullable = false, length = 150)
    private String originalFilename;

    @Column(name = "file_size_bytes", nullable = false)
    private Long fileSizeBytes;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    @Column(name = "checksum_sha256", nullable = false, length = 64)
    private String checksumSha256;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public ParcelPhoto() {
    }

    public ParcelPhoto(Society society, Parcel parcel, ParcelIntake intake, PhotoType photoType,
                       String storagePath, String originalFilename, Long fileSizeBytes,
                       String contentType, String checksumSha256) {
        this.society = society;
        this.parcel = parcel;
        this.intake = intake;
        this.photoType = photoType;
        this.storagePath = storagePath;
        this.originalFilename = originalFilename;
        this.fileSizeBytes = fileSizeBytes;
        this.contentType = contentType;
        this.checksumSha256 = checksumSha256;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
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

    public ParcelIntake getIntake() {
        return intake;
    }

    public void setIntake(ParcelIntake intake) {
        this.intake = intake;
    }

    public PhotoType getPhotoType() {
        return photoType;
    }

    public void setPhotoType(PhotoType photoType) {
        this.photoType = photoType;
    }

    public String getStoragePath() {
        return storagePath;
    }

    public void setStoragePath(String storagePath) {
        this.storagePath = storagePath;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public void setOriginalFilename(String originalFilename) {
        this.originalFilename = originalFilename;
    }

    public Long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(Long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public String getChecksumSha256() {
        return checksumSha256;
    }

    public void setChecksumSha256(String checksumSha256) {
        this.checksumSha256 = checksumSha256;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ParcelPhoto that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return ParcelPhoto.class.hashCode();
    }

    @Override
    public String toString() {
        return "ParcelPhoto{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", parcelId=" + (parcel != null ? parcel.getId() : null) +
                ", intakeId=" + (intake != null ? intake.getId() : null) +
                ", photoType=" + photoType +
                ", storagePath='" + storagePath + '\'' +
                ", originalFilename='" + originalFilename + '\'' +
                ", fileSizeBytes=" + fileSizeBytes +
                ", contentType='" + contentType + '\'' +
                ", createdAt=" + createdAt +
                '}';
    }
}

