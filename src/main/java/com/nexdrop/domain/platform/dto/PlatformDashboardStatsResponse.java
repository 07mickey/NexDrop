package com.nexdrop.domain.platform.dto;

import java.util.List;

public record PlatformDashboardStatsResponse(
        long totalSocieties,
        long activeSocieties,
        long suspendedSocieties,
        long pendingApplications,
        long approvedApplications,
        long rejectedApplications,
        long totalAdmins,
        long totalResidents,
        long totalStaff,
        long totalParcels,
        long totalReceivedAtReception,
        long totalAssignedToRunners,
        long totalDeliveredParcels,
        long openSupportIssues,
        long criticalSupportIssues,
        List<PlatformAuditLogResponse> recentEvents
) {
}
