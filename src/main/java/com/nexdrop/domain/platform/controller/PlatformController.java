package com.nexdrop.domain.platform.controller;

import com.nexdrop.domain.admin.dto.UpdateStaffStatusRequest;
import com.nexdrop.domain.platform.dto.*;
import com.nexdrop.domain.platform.model.RegistrationRequestStatus;
import com.nexdrop.domain.platform.service.PlatformService;
import com.nexdrop.security.auth.NexDropPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Tag(name = "Platform Administration", description = "Endpoints for public society onboarding and Platform Super Admin management")
public class PlatformController {

    private final PlatformService platformService;

    public PlatformController(PlatformService platformService) {
        this.platformService = platformService;
    }

    /**
     * Public society registration application submission.
     */
    @PostMapping("/api/v1/public/society-registrations")
    @Operation(summary = "Submit Society Onboarding Application", description = "Allows apartment society representatives to submit an onboarding request for review")
    public ResponseEntity<SocietyRegistrationResponse> submitSocietyRegistration(
            @Valid @RequestBody PublicSocietyRegistrationRequest request,
            HttpServletRequest httpRequest) {
        String clientIp = resolveClientIp(httpRequest);
        SocietyRegistrationResponse response = platformService.submitRegistration(request, clientIp);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Platform Super Admin overview stats.
     */
    @GetMapping("/api/v1/platform/stats")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Platform Dashboard Statistics", description = "Returns aggregated platform metrics for Super Admin dashboard")
    public ResponseEntity<PlatformDashboardStatsResponse> getPlatformStats() {
        return ResponseEntity.ok(platformService.getDashboardStats());
    }

    /**
     * Lists registration applications with optional status filter.
     */
    @GetMapping("/api/v1/platform/society-requests")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "List Society Applications", description = "Lists society registration requests with optional status filtering")
    public ResponseEntity<List<SocietyRegistrationResponse>> listApplications(
            @RequestParam(required = false) RegistrationRequestStatus status) {
        return ResponseEntity.ok(platformService.listApplications(status));
    }

    /**
     * Gets details of a single registration application.
     */
    @GetMapping("/api/v1/platform/society-requests/{id}")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Get Society Application Details", description = "Retrieves complete details of a specific society application")
    public ResponseEntity<SocietyRegistrationResponse> getApplicationDetails(@PathVariable Long id) {
        return ResponseEntity.ok(platformService.getApplicationDetails(id));
    }

    /**
     * Approves an onboarding application, provisioning the society, admin ID, and
     * activation token.
     */
    @PostMapping("/api/v1/platform/society-requests/{id}/approve")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Approve Society Application", description = "Provisions society, generates ADM-XXXX ID and activation token for Society Admin")
    public ResponseEntity<SocietyApprovalResponse> approveApplication(
            @PathVariable Long id,
            @AuthenticationPrincipal NexDropPrincipal principal,
            HttpServletRequest httpRequest) {
        String clientIp = resolveClientIp(httpRequest);
        SocietyApprovalResponse response = platformService.approveApplication(id, principal.userId(), clientIp);
        return ResponseEntity.ok(response);
    }

    /**
     * Rejects an onboarding application with a mandatory reason.
     */
    @PostMapping("/api/v1/platform/society-requests/{id}/reject")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Reject Society Application", description = "Rejects a society registration application with an explanation")
    public ResponseEntity<SocietyRegistrationResponse> rejectApplication(
            @PathVariable Long id,
            @Valid @RequestBody SocietyRejectionRequest request,
            @AuthenticationPrincipal NexDropPrincipal principal,
            HttpServletRequest httpRequest) {
        String clientIp = resolveClientIp(httpRequest);
        SocietyRegistrationResponse response = platformService.rejectApplication(id, request, principal.userId(),
                clientIp);
        return ResponseEntity.ok(response);
    }

    /**
     * Lists all registered societies.
     */
    @GetMapping("/api/v1/platform/societies")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "List Societies", description = "Lists all societies registered on the NexDrop platform with metrics")
    public ResponseEntity<List<PlatformSocietyResponse>> listSocieties(
            @RequestParam(required = false) com.nexdrop.domain.user.model.SocietyStatus status) {
        return ResponseEntity.ok(platformService.listSocieties(status));
    }

    /**
     * Approves a registered society with provisional access.
     */
    @PostMapping("/api/v1/platform/societies/{id}/approve")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Approve Society", description = "Transitions a PENDING_REVIEW society to APPROVED status")
    public ResponseEntity<PlatformSocietyResponse> approveSociety(
            @PathVariable Long id,
            @AuthenticationPrincipal NexDropPrincipal principal,
            HttpServletRequest httpRequest) {
        String clientIp = resolveClientIp(httpRequest);
        return ResponseEntity.ok(platformService.approveSociety(id, principal.userId(), clientIp));
    }

    /**
     * Rejects a registered society with a mandatory reason.
     */
    @PostMapping("/api/v1/platform/societies/{id}/reject")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Reject Society", description = "Rejects a PENDING_REVIEW society with an explanation")
    public ResponseEntity<PlatformSocietyResponse> rejectSociety(
            @PathVariable Long id,
            @Valid @RequestBody SocietyRejectionRequest request,
            @AuthenticationPrincipal NexDropPrincipal principal,
            HttpServletRequest httpRequest) {
        String clientIp = resolveClientIp(httpRequest);
        return ResponseEntity.ok(platformService.rejectSociety(id, request, principal.userId(), clientIp));
    }

    /**
     * Gets detailed information for a single society.
     */
    @GetMapping("/api/v1/platform/societies/{id}")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Get Society Details", description = "Retrieves information and metrics for a specific society")
    public ResponseEntity<PlatformSocietyResponse> getSocietyDetails(@PathVariable Long id) {
        return ResponseEntity.ok(platformService.getSocietyDetails(id));
    }

    /**
     * Suspends a society, locking out its members immediately.
     */
    @PostMapping("/api/v1/platform/societies/{id}/suspend")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Suspend Society", description = "Suspends a society and invalidates access for its members")
    public ResponseEntity<PlatformSocietyResponse> suspendSociety(
            @PathVariable Long id,
            @Valid @RequestBody SuspendSocietyRequest request,
            @AuthenticationPrincipal NexDropPrincipal principal,
            HttpServletRequest httpRequest) {
        String clientIp = resolveClientIp(httpRequest);
        PlatformSocietyResponse response = platformService.suspendSociety(id, request, principal.userId(), clientIp);
        return ResponseEntity.ok(response);
    }

    /**
     * Reactivates a suspended society.
     */
    @PostMapping("/api/v1/platform/societies/{id}/reactivate")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Reactivate Society", description = "Re-enables access for an apartment society")
    public ResponseEntity<PlatformSocietyResponse> reactivateSociety(
            @PathVariable Long id,
            @AuthenticationPrincipal NexDropPrincipal principal,
            HttpServletRequest httpRequest) {
        String clientIp = resolveClientIp(httpRequest);
        PlatformSocietyResponse response = platformService.reactivateSociety(id, principal.userId(), clientIp);
        return ResponseEntity.ok(response);
    }

    /**
     * Lists platform compliance audit logs.
     */
    @GetMapping("/api/v1/platform/audit-logs")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "List Platform Audit Logs", description = "Lists platform-wide administrative compliance audit logs")
    public ResponseEntity<List<PlatformAuditLogResponse>> listPlatformAuditLogs() {
        return ResponseEntity.ok(platformService.listPlatformAuditLogs());
    }

    /**
     * Lists users associated with a specific society.
     */
    @GetMapping("/api/v1/platform/societies/{id}/users")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "List Society Users", description = "Retrieves all user accounts for a given society")
    public ResponseEntity<List<SocietyUserResponse>> getSocietyUsers(@PathVariable Long id) {
        return ResponseEntity.ok(platformService.getSocietyUsers(id));
    }

    /**
     * Initiates a single-use secure password reset for the society's administrator.
     */
    @PostMapping("/api/v1/platform/societies/{id}/admin/reset-password")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Reset Society Admin Password", description = "Generates a single-use expiring password reset token for the society administrator")
    public ResponseEntity<SocietyAdminResetResponse> resetSocietyAdminPassword(
            @PathVariable Long id,
            @AuthenticationPrincipal NexDropPrincipal principal,
            HttpServletRequest httpRequest) {
        String clientIp = resolveClientIp(httpRequest);
        return ResponseEntity.ok(platformService.resetSocietyAdminPassword(id, principal.userId(), clientIp));
    }

    /**
     * Updates active/inactive status of a user within a society.
     */
    @PatchMapping("/api/v1/platform/societies/{id}/users/{userId}/status")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Update Society User Status", description = "Activates or deactivates a user account in a society")
    public ResponseEntity<SocietyUserResponse> updateSocietyUserStatus(
            @PathVariable Long id,
            @PathVariable Long userId,
            @RequestBody UpdateStaffStatusRequest request,
            @AuthenticationPrincipal NexDropPrincipal principal,
            HttpServletRequest httpRequest) {
        String clientIp = resolveClientIp(httpRequest);
        return ResponseEntity.ok(platformService.updateSocietyUserStatus(id, userId, request.active(), principal.userId(), clientIp));
    }

    /**
     * Retrieves aggregated usage and telemetry for a specific society.
     */
    @GetMapping("/api/v1/platform/societies/{id}/usage")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    @Operation(summary = "Get Society Usage Telemetry", description = "Returns aggregated metrics and audit trail for a specific society")
    public ResponseEntity<SocietyUsageMonitoringResponse> getSocietyUsage(@PathVariable Long id) {
        return ResponseEntity.ok(platformService.getSocietyUsage(id));
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "127.0.0.1";
    }
}
