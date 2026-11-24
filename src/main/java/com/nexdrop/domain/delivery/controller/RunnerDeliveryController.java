package com.nexdrop.domain.delivery.controller;

import com.nexdrop.domain.delivery.dto.DeliveryAssignmentResponse;
import com.nexdrop.domain.delivery.dto.DeliveryBookingResponse;
import com.nexdrop.domain.delivery.service.DeliveryService;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.security.auth.NexDropPrincipal;
import com.nexdrop.security.auth.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST Controller for Runner Delivery operations.
 */
@RestController
@RequestMapping("/api/v1/runner/deliveries")
@Tag(name = "Runner Deliveries", description = "Endpoints for delivery runners to view assigned runs and execution details")
public class RunnerDeliveryController {

    private final DeliveryService deliveryService;

    public RunnerDeliveryController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @GetMapping
    @Operation(summary = "List Assigned Deliveries", description = "Runners view their active assigned doorstep deliveries")
    public ResponseEntity<List<DeliveryAssignmentResponse>> listRunnerAssignments(
            @RequestParam(value = "societyId", required = false) Long societyId,
            @RequestParam(value = "runnerId", required = false) Long runnerId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RUNNER);
            societyId = principal.societyId();
            runnerId = principal.userId();
        }
        List<DeliveryAssignmentResponse> assignments = deliveryService.listRunnerAssignments(societyId, runnerId);
        return ResponseEntity.ok(assignments);
    }

    @GetMapping("/{assignmentId}")
    @Operation(summary = "Get Delivery Details for Runner", description = "Runners view booking details, address, and bundled parcels for a specific run")
    public ResponseEntity<DeliveryBookingResponse> getRunnerDeliveryDetails(
            @PathVariable("assignmentId") Long assignmentId,
            @RequestParam(value = "societyId", required = false) Long societyId,
            @RequestParam(value = "runnerId", required = false) Long runnerId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RUNNER);
            societyId = principal.societyId();
            runnerId = principal.userId();
        }
        DeliveryBookingResponse details = deliveryService.getRunnerDeliveryDetails(assignmentId, societyId, runnerId);
        return ResponseEntity.ok(details);
    }

    @PostMapping("/{assignmentId}/pickup")
    @Operation(summary = "Confirm Delivery Pickup", description = "Runners confirm physical collection of parcels to begin delivery")
    public ResponseEntity<DeliveryAssignmentResponse> confirmPickup(
            @PathVariable("assignmentId") Long assignmentId,
            @RequestParam(value = "societyId", required = false) Long societyId,
            @RequestParam(value = "runnerId", required = false) Long runnerId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RUNNER);
            societyId = principal.societyId();
            runnerId = principal.userId();
        }
        DeliveryAssignmentResponse response = deliveryService.confirmRunnerPickup(assignmentId, societyId, runnerId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/history")
    @Operation(summary = "Runner Delivery History", description = "Runners view their completed and past deliveries")
    public ResponseEntity<List<DeliveryAssignmentResponse>> listRunnerHistory(
            @RequestParam(value = "societyId", required = false) Long societyId,
            @RequestParam(value = "runnerId", required = false) Long runnerId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RUNNER);
            societyId = principal.societyId();
            runnerId = principal.userId();
        }
        List<DeliveryAssignmentResponse> history = deliveryService.listRunnerHistory(societyId, runnerId);
        return ResponseEntity.ok(history);
    }
}
