package com.nexdrop.domain.specialrequest.dto;

import com.nexdrop.domain.specialrequest.model.SpecialRequest;
import com.nexdrop.domain.specialrequest.model.SpecialRequestCategory;
import com.nexdrop.domain.specialrequest.model.SpecialRequestPriority;
import com.nexdrop.domain.specialrequest.model.SpecialRequestStatus;

import java.time.LocalDateTime;

public record SpecialRequestResponse(
        Long id,
        Long societyId,
        Long residentId,
        String residentName,
        String residentPhone,
        Long unitId,
        String unitNumber,
        String buildingName,
        Long parcelId,
        String parcelTrackingNumber,
        SpecialRequestCategory category,
        String categoryDisplayName,
        String description,
        SpecialRequestPriority priority,
        SpecialRequestStatus status,
        Long assignedStaffId,
        String assignedStaffName,
        String staffNotes,
        String rejectionReason,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime resolvedAt
) {
    public static SpecialRequestResponse fromEntity(SpecialRequest req) {
        String residentName = req.getResident() != null ? req.getResident().getFullName() : null;
        String residentPhone = req.getResident() != null ? req.getResident().getPhoneNumber() : null;
        Long unitId = req.getUnit() != null ? req.getUnit().getId() : null;
        String unitNumber = req.getUnit() != null ? req.getUnit().getUnitNumber() : null;
        String buildingName = (req.getUnit() != null && req.getUnit().getBuilding() != null)
                ? req.getUnit().getBuilding().getName() : null;
        Long parcelId = req.getParcel() != null ? req.getParcel().getId() : null;
        String parcelTrackingNumber = req.getParcel() != null ? req.getParcel().getTrackingNumber() : null;
        Long staffId = req.getAssignedStaff() != null ? req.getAssignedStaff().getId() : null;
        String staffName = req.getAssignedStaff() != null ? req.getAssignedStaff().getFullName() : null;

        return new SpecialRequestResponse(
                req.getId(),
                req.getSociety().getId(),
                req.getResident().getId(),
                residentName,
                residentPhone,
                unitId,
                unitNumber,
                buildingName,
                parcelId,
                parcelTrackingNumber,
                req.getCategory(),
                req.getCategory() != null ? req.getCategory().getDisplayName() : null,
                req.getDescription(),
                req.getPriority(),
                req.getStatus(),
                staffId,
                staffName,
                req.getStaffNotes(),
                req.getRejectionReason(),
                req.getCreatedAt(),
                req.getUpdatedAt(),
                req.getResolvedAt()
        );
    }
}
