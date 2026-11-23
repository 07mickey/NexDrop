package com.nexdrop.domain.user.dto;

import com.nexdrop.domain.user.model.ApartmentUnit;

/**
 * Summary DTO of an apartment unit for society management and reception operations.
 */
public record ApartmentUnitSummaryResponse(
        Long id,
        String unitNumber,
        int floorNumber,
        Long buildingId,
        String buildingName
) {
    public static ApartmentUnitSummaryResponse fromEntity(ApartmentUnit unit) {
        if (unit == null) {
            return null;
        }
        Long buildingId = unit.getBuilding() != null ? unit.getBuilding().getId() : null;
        String buildingName = unit.getBuilding() != null ? unit.getBuilding().getName() : null;
        return new ApartmentUnitSummaryResponse(
                unit.getId(),
                unit.getUnitNumber(),
                unit.getFloorNumber(),
                buildingId,
                buildingName
        );
    }
}
