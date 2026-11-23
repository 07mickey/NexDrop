package com.nexdrop.domain.parcel.dto;

import com.nexdrop.domain.parcel.model.IntakeType;
import com.nexdrop.domain.parcel.model.PackageCondition;
import java.time.LocalDateTime;

/**
 * Response DTO representing physical parcel intake check-in details.
 */
public record ParcelIntakeResponse(
        Long id,
        IntakeType intakeType,
        PackageCondition conditionStatus,
        String holdingRack,
        Long staffId,
        String staffName,
        String staffNotes,
        LocalDateTime intakeTimestamp
) {
}

