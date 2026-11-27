package com.nexdrop.domain.admin.controller;

import com.nexdrop.domain.admin.dto.AdminDashboardStatsResponse;
import com.nexdrop.domain.admin.dto.CreateStaffRequest;
import com.nexdrop.domain.admin.dto.StaffUserResponse;
import com.nexdrop.domain.admin.service.AdminMonitoringService;
import com.nexdrop.domain.parcel.dto.ParcelResponse;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.security.auth.NexDropPrincipal;
import com.nexdrop.security.auth.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST Controller for Administrator operations and society monitoring.
 * Strictly accessible by ADMIN role.
 * Does NOT expose raw OTP or OTP reveal capabilities.
 */
@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin Operations", description = "Endpoints for society administrators to monitor parcel custody, metrics, and manage staff")
public class AdminMonitoringController {

    private final AdminMonitoringService adminMonitoringService;

    public AdminMonitoringController(AdminMonitoringService adminMonitoringService) {
        this.adminMonitoringService = adminMonitoringService;
    }

    @GetMapping("/dashboard/stats")
    @Operation(summary = "Get Dashboard Stats", description = "Derives real-time parcel and operational metrics for admin dashboard")
    public ResponseEntity<AdminDashboardStatsResponse> getDashboardStats(
            @RequestParam(value = "societyId", required = false) Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
        }
        AdminDashboardStatsResponse stats = adminMonitoringService.getDashboardStats(societyId);
        return ResponseEntity.ok(stats);
    }

    @GetMapping("/parcels")
    @Operation(summary = "List Society Parcels", description = "Lists all parcels within the society for monitoring (without OTP exposure)")
    public ResponseEntity<List<ParcelResponse>> listParcels(
            @RequestParam(value = "societyId", required = false) Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
        }
        List<ParcelResponse> parcels = adminMonitoringService.listParcels(societyId);
        return ResponseEntity.ok(parcels);
    }

    @GetMapping("/staff")
    @Operation(summary = "List Staff Directory", description = "Lists all staff members (reception, runners, admins) in the society")
    public ResponseEntity<List<StaffUserResponse>> listStaff(
            @RequestParam(value = "societyId", required = false) Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
        }
        List<StaffUserResponse> staff = adminMonitoringService.listStaff(societyId);
        return ResponseEntity.ok(staff);
    }

    @PostMapping("/staff")
    @Operation(summary = "Provision Staff Member", description = "Creates a new staff member account (RECEPTION or RUNNER)")
    public ResponseEntity<StaffUserResponse> createStaff(
            @Valid @RequestBody CreateStaffRequest request,
            @RequestParam(value = "societyId", required = false) Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
        }
        StaffUserResponse staff = adminMonitoringService.createStaff(societyId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(staff);
    }

    @PostMapping("/staff/invite")
    @Operation(summary = "Invite Staff Member", description = "Generates a single-use cryptographically secure invitation token and link for staff onboarding")
    public ResponseEntity<com.nexdrop.domain.admin.dto.StaffInvitationResponse> inviteStaff(
            @Valid @RequestBody com.nexdrop.domain.admin.dto.InviteStaffRequest request,
            @RequestParam(value = "societyId", required = false) Long societyId,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        Long adminUserId = null;
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
            adminUserId = principal.userId();
        }
        String clientIp = resolveClientIp(httpRequest);
        com.nexdrop.domain.admin.dto.StaffInvitationResponse response = adminMonitoringService.inviteStaff(societyId, adminUserId, request, clientIp);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/staff/invitations")
    @Operation(summary = "List Staff Invitations", description = "Lists all pending, activated, revoked, and expired staff invitations")
    public ResponseEntity<List<com.nexdrop.domain.admin.dto.StaffInvitationResponse>> listInvitations(
            @RequestParam(value = "societyId", required = false) Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
        }
        return ResponseEntity.ok(adminMonitoringService.listInvitations(societyId));
    }

    @DeleteMapping("/staff/invitations/{id}")
    @Operation(summary = "Revoke Staff Invitation", description = "Revokes an unused pending staff invitation")
    public ResponseEntity<com.nexdrop.domain.admin.dto.StaffInvitationResponse> revokeInvitation(
            @PathVariable("id") Long invitationId,
            @RequestParam(value = "societyId", required = false) Long societyId,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        Long adminUserId = null;
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
            adminUserId = principal.userId();
        }
        String clientIp = resolveClientIp(httpRequest);
        return ResponseEntity.ok(adminMonitoringService.revokeInvitation(societyId, adminUserId, invitationId, clientIp));
    }

    @GetMapping("/staff/activity")
    @Operation(summary = "Get Staff Account Activity Log", description = "Retrieves recent audit log entries for staff accounts")
    public ResponseEntity<List<com.nexdrop.domain.admin.dto.AccountAuditLogResponse>> listStaffActivity(
            @RequestParam(value = "societyId", required = false) Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
        }
        return ResponseEntity.ok(adminMonitoringService.listStaffActivity(societyId));
    }

    @PatchMapping("/staff/{userId}/status")
    @Operation(summary = "Update Staff Status", description = "Explicitly activates or deactivates a staff member's account access (idempotent)")
    public ResponseEntity<StaffUserResponse> updateStaffStatus(
            @PathVariable("userId") Long userId,
            @Valid @RequestBody com.nexdrop.domain.admin.dto.UpdateStaffStatusRequest request,
            @RequestParam(value = "societyId", required = false) Long societyId,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        Long adminUserId = null;
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
            adminUserId = principal.userId();
        }
        String clientIp = resolveClientIp(httpRequest);
        StaffUserResponse staff = adminMonitoringService.updateStaffStatus(societyId, adminUserId, userId, request.active(), clientIp);
        return ResponseEntity.ok(staff);
    }

    @PatchMapping("/residents/{userId}/verify-unit")
    @Operation(summary = "Verify Resident Unit", description = "Approves or rejects a resident's unit ownership association")
    public ResponseEntity<com.nexdrop.security.auth.dto.UserProfileResponse> verifyResidentUnit(
            @PathVariable("userId") Long userId,
            @Valid @RequestBody com.nexdrop.domain.admin.dto.VerifyResidentUnitRequest request,
            @RequestParam(value = "societyId", required = false) Long societyId,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        Long adminUserId = null;
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
            adminUserId = principal.userId();
        }
        String clientIp = resolveClientIp(httpRequest);
        com.nexdrop.security.auth.dto.UserProfileResponse profile = adminMonitoringService.verifyResidentUnit(societyId, adminUserId, userId, request.verified(), clientIp);
        return ResponseEntity.ok(profile);
    }

    @PatchMapping("/staff/{userId}/toggle-status")
    @Operation(summary = "Toggle Staff Status", description = "Activates or deactivates a staff member's account access")
    public ResponseEntity<StaffUserResponse> toggleStaffStatus(
            @PathVariable("userId") Long userId,
            @RequestParam(value = "societyId", required = false) Long societyId,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        Long adminUserId = null;
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
            adminUserId = principal.userId();
        }
        String clientIp = resolveClientIp(httpRequest);
        StaffUserResponse staff = adminMonitoringService.toggleStaffStatus(societyId, adminUserId, userId, clientIp);
        return ResponseEntity.ok(staff);
    }

    @PostMapping("/staff/{userId}/reset-password")
    @Operation(summary = "Reset Staff Password", description = "Generates a single-use password reset token for a staff member and invalidates their active sessions")
    public ResponseEntity<com.nexdrop.domain.admin.dto.StaffPasswordResetResponse> resetStaffPassword(
            @PathVariable("userId") Long userId,
            @RequestParam(value = "societyId", required = false) Long societyId,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        Long adminUserId = null;
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
            adminUserId = principal.userId();
        }
        String clientIp = resolveClientIp(httpRequest);
        com.nexdrop.domain.admin.dto.StaffPasswordResetResponse response = adminMonitoringService.initiateStaffPasswordReset(societyId, adminUserId, userId, clientIp);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/staff/{userId}")
    @Operation(summary = "Get Staff Member Details", description = "Retrieves details of a staff member")
    public ResponseEntity<StaffUserResponse> getStaffUser(
            @PathVariable("userId") Long userId,
            @RequestParam(value = "societyId", required = false) Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
        }
        return ResponseEntity.ok(adminMonitoringService.getStaffUser(societyId, userId));
    }

    @GetMapping("/residents")
    @Operation(summary = "List Society Residents", description = "Lists all registered residents in the society including verification status")
    public ResponseEntity<List<com.nexdrop.security.auth.dto.UserProfileResponse>> listResidents(
            @RequestParam(value = "societyId", required = false) Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
        }
        return ResponseEntity.ok(adminMonitoringService.listResidents(societyId));
    }

    @GetMapping("/runner-assignments")
    @Operation(summary = "List Society Runner Assignments", description = "Lists all doorstep delivery runner assignments for administrative oversight")
    public ResponseEntity<List<com.nexdrop.domain.delivery.dto.DeliveryAssignmentResponse>> listRunnerAssignments(
            @RequestParam(value = "societyId", required = false) Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
        }
        return ResponseEntity.ok(adminMonitoringService.listRunnerAssignments(societyId));
    }

    private String resolveClientIp(jakarta.servlet.http.HttpServletRequest request) {
        if (request == null) {
            return "127.0.0.1";
        }
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "127.0.0.1";
    }
}
