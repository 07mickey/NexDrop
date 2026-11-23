package com.nexdrop.domain.parcel.model;

/**
 * Parcel custody lifecycle states from pre-registration to final handover.
 */
public enum ParcelStatus {
    EXPECTED,
    RECEIVED_AT_RECEPTION,
    SCHEDULED_FOR_DELIVERY,
    READY_FOR_PICKUP,
    OUT_FOR_DELIVERY,
    DELIVERED_TO_DOORSTEP,
    COLLECTED_AT_RECEPTION,
    DELIVERY_FAILED,
    RETURNED_TO_STORAGE,
    DELIVERED_DIRECT_RESIDENT_CONFIRMED
}

