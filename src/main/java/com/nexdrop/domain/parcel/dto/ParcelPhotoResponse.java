package com.nexdrop.domain.parcel.dto;

import com.nexdrop.domain.parcel.model.PhotoType;
import java.time.LocalDateTime;

/**
 * Response DTO representing parcel photo metadata.
 */
public record ParcelPhotoResponse(
        Long id,
        PhotoType photoType,
        String storagePath,
        String originalFilename,
        Long fileSizeBytes,
        String contentType,
        String checksumSha256,
        LocalDateTime createdAt
) {
}

