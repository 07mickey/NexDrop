package com.nexdrop.domain.parcel.dto;

import com.nexdrop.domain.parcel.model.DeliveryRestriction;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Command/Request to pre-register an upcoming expected shipment.
 */
public record PreRegisterParcelRequest(
        @NotNull(message = "societyId is required")
        Long societyId,

        @NotNull(message = "residentId is required")
        Long residentId,

        Long unitId,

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

        LocalDate expectedDate
) {
    public PreRegisterParcelRequest {
        if (deliveryRestriction == null) {
            deliveryRestriction = DeliveryRestriction.STANDARD;
        }
    }
}

