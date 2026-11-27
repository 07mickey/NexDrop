package com.nexdrop.domain.platform.dto;

import java.util.List;

public record SocietyUsageMonitoringResponse(
                Long societyId,
                String societyName,
                String societyCode,
                boolean isActive,
                long totalResidents,
                long totalStaff,
                long totalAdmins,
                long totalParcelsRegistered,
                long parcelsReceivedAtReception,
                long parcelsAssignedToRunners,
                long completedDeliveries,
                long pendingDeliveries,
                long openSupportIssues,
                List<PlatformAuditLogResponse> recentEvents) {
}
