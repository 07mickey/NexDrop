package com.nexdrop.domain.parcel.dto;

import com.nexdrop.domain.parcel.model.PhotoType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * DTO representing package photograph metadata for intake or delivery verification.
 */
public record ParcelPhotoDto(
        @NotBlank(message = "storagePath is required")
        String storagePath,

        @NotBlank(message = "originalFilename is required")
        String originalFilename,

        @NotNull(message = "fileSizeBytes is required")
        Long fileSizeBytes,

        @NotBlank(message = "contentType is required")
        String contentType,

        @NotBlank(message = "checksumSha256 is required")
        String checksumSha256,

        PhotoType photoType
) {
    public ParcelPhotoDto {
        if (photoType == null) {
            photoType = PhotoType.INTAKE_CONDITION;
        }
    }
}

