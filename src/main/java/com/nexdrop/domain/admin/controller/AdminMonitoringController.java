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

    @PatchMapping("/staff/{userId}/toggle-status")
    @Operation(summary = "Toggle Staff Status", description = "Activates or deactivates a staff member's account access")
    public ResponseEntity<StaffUserResponse> toggleStaffStatus(
            @PathVariable("userId") Long userId,
            @RequestParam(value = "societyId", required = false) Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.ADMIN);
            societyId = principal.societyId();
        }
        StaffUserResponse staff = adminMonitoringService.toggleStaffStatus(societyId, userId);
        return ResponseEntity.ok(staff);
    }
}
