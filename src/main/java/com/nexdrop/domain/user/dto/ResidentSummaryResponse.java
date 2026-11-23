package com.nexdrop.domain.user.dto;

import com.nexdrop.domain.user.model.User;

/**
 * Summary DTO of a registered resident for society staff intake and directory operations.
 */
public record ResidentSummaryResponse(
        Long id,
        String fullName,
        String phoneNumber,
        Long unitId,
        String unitNumber,
        String buildingName
) {
    public static ResidentSummaryResponse fromEntity(User user) {
        if (user == null) {
            return null;
        }
        Long unitId = user.getUnit() != null ? user.getUnit().getId() : null;
        String unitNumber = user.getUnit() != null ? user.getUnit().getUnitNumber() : null;
        String buildingName = (user.getUnit() != null && user.getUnit().getBuilding() != null)
                ? user.getUnit().getBuilding().getName()
                : null;
        return new ResidentSummaryResponse(
                user.getId(),
                user.getFullName(),
                user.getPhoneNumber(),
                unitId,
                unitNumber,
                buildingName
        );
    }
}
