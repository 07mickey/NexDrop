package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.ItemDeliveryStatus;

/**
 * Outcome record for an individual parcel during a delivery attempt visit.
 */
public record ParcelOutcomeItem(
        Long parcelId,
        ItemDeliveryStatus itemDeliveryStatus,
        String outcomeNotes
) {
    public ParcelOutcomeItem {
        if (parcelId == null) {
            throw new IllegalArgumentException("parcelId must not be null");
        }
        if (itemDeliveryStatus == null) {
            throw new IllegalArgumentException("itemDeliveryStatus must not be null");
        }
    }
}

