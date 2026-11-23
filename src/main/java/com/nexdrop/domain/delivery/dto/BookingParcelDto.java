package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.BookingParcel;
import com.nexdrop.domain.delivery.model.ItemDeliveryStatus;

/**
 * DTO representing an individual parcel bundled into a delivery booking.
 */
public record BookingParcelDto(
        Long id,
        Long parcelId,
        String trackingNumber,
        String courierPartner,
        String vendorName,
        ItemDeliveryStatus itemDeliveryStatus,
        String outcomeNotes
) {
    public static BookingParcelDto fromEntity(BookingParcel bp) {
        if (bp == null) {
            return null;
        }
        return new BookingParcelDto(
                bp.getId(),
                bp.getParcel().getId(),
                bp.getParcel().getTrackingNumber(),
                bp.getParcel().getCourierPartner(),
                bp.getParcel().getVendorName(),
                bp.getItemDeliveryStatus(),
                bp.getOutcomeNotes()
        );
    }
}
