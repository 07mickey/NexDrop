package com.nexdrop.domain.parcel.dto;

import com.nexdrop.domain.parcel.model.PackageCondition;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Command/Request for reception staff to record physical intake of an expected parcel.
 */
public record ParcelIntakeRequest(
        @NotNull(message = "societyId is required")
        Long societyId,

        @NotNull(message = "staffId is required")
        Long staffId,

        @NotBlank(message = "holdingLocation is required")
        @Size(max = 50, message = "holdingLocation must not exceed 50 characters")
        String holdingLocation,

        @NotNull(message = "conditionStatus is required")
        PackageCondition conditionStatus,

        String staffNotes,

        List<ParcelPhotoDto> photos
) {
    public ParcelIntakeRequest {
        if (photos == null) {
            photos = List.of();
        }
    }
}

