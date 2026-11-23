package com.nexdrop.domain.delivery.model;

/**
 * Item-level delivery outcome for parcels bundled within a delivery booking.
 * Maps to booking_parcels.item_delivery_status enum in MySQL.
 */
public enum ItemDeliveryStatus {
    PENDING,
    DELIVERED,
    FAILED_DAMAGED,
    REJECTED_BY_RESIDENT
}

