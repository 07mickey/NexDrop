package com.nexdrop.domain.delivery.model;

/**
 * Lifecycle status of a delivery booking.
 * Maps to delivery_bookings.status enum in MySQL.
 */
public enum BookingStatus {
    CONFIRMED,
    DISPATCHED,
    COMPLETED,
    CANCELLED,
    FAILED
}

