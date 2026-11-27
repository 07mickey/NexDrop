package com.nexdrop.domain.admin.dto;

/**
 * Real-time operational metrics for the Admin Dashboard derived directly from database queries.
 */
public record AdminDashboardStatsResponse(
        long totalParcels,
        long storedParcels,
        long outForDeliveryParcels,
        long deliveredParcels,
        long activeRunners,
        long totalResidents,
        long totalReception,
        long activeDeliveries,
        long completedDeliveries,
        long activeReception,
        long pendingStaffInvitations,
        long unverifiedResidents
) {
    public AdminDashboardStatsResponse(
            long totalParcels, long storedParcels, long outForDeliveryParcels,
            long deliveredParcels, long activeRunners, long totalResidents,
            long totalReception, long activeDeliveries, long completedDeliveries) {
        this(totalParcels, storedParcels, outForDeliveryParcels, deliveredParcels,
             activeRunners, totalResidents, totalReception, activeDeliveries, completedDeliveries,
             totalReception, 0L, 0L);
    }
}
