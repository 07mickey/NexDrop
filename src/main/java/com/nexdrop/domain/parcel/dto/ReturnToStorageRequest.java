package com.nexdrop.domain.parcel.dto;

import com.nexdrop.domain.parcel.model.PackageCondition;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Command/Request for reception staff to return a failed/undelivered parcel to storage racks.
 */
public record ReturnToStorageRequest(
        @NotNull(message = "societyId is required")
        Long societyId,

        @NotNull(message = "staffId is required")
        Long staffId,

        @NotBlank(message = "holdingLocation is required")
        @Size(max = 50, message = "holdingLocation must not exceed 50 characters")
        String holdingLocation,

        @NotNull(message = "conditionStatus is required")
        PackageCondition conditionStatus,

        String staffNotes
) {
}

