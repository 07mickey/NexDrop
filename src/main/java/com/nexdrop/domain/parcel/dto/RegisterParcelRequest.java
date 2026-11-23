package com.nexdrop.domain.parcel.dto;

import com.nexdrop.domain.parcel.model.DeliveryRestriction;
import com.nexdrop.domain.parcel.model.PackageCondition;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Command/Request for reception staff to register a newly arrived parcel and record physical intake.
 */
public record RegisterParcelRequest(
        @NotNull(message = "societyId is required")
        Long societyId,

        @NotNull(message = "unitId is required")
        Long unitId,

        @NotNull(message = "residentId is required")
        Long residentId,

        @NotNull(message = "staffId is required")
        Long staffId,

        @NotBlank(message = "trackingNumber is required")
        @Size(max = 64, message = "trackingNumber must not exceed 64 characters")
        String trackingNumber,

        @NotBlank(message = "courierPartner is required")
        @Size(max = 60, message = "courierPartner must not exceed 60 characters")
        String courierPartner,

        @Size(max = 100, message = "vendorName must not exceed 100 characters")
        String vendorName,

        @Size(max = 200, message = "itemDescription must not exceed 200 characters")
        String itemDescription,

        DeliveryRestriction deliveryRestriction,

        @NotBlank(message = "holdingLocation is required")
        @Size(max = 50, message = "holdingLocation must not exceed 50 characters")
        String holdingLocation,

        @NotNull(message = "conditionStatus is required")
        PackageCondition conditionStatus,

        String staffNotes,

        List<ParcelPhotoDto> photos
) {
    public RegisterParcelRequest {
        if (deliveryRestriction == null) {
            deliveryRestriction = DeliveryRestriction.STANDARD;
        }
        if (photos == null) {
            photos = List.of();
        }
    }
}

