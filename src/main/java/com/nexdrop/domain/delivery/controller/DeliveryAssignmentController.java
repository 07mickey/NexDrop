package com.nexdrop.domain.delivery.controller;

import com.nexdrop.domain.delivery.dto.AssignRunnerRequest;
import com.nexdrop.domain.delivery.dto.DeliveryAssignmentResponse;
import com.nexdrop.domain.delivery.dto.DeliveryBookingResponse;
import com.nexdrop.domain.delivery.dto.RunnerDetailsResponse;
import com.nexdrop.domain.delivery.service.DeliveryService;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.security.auth.NexDropPrincipal;
import com.nexdrop.security.auth.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST Controller for Runner Assignment operations (Reception / Admin Staff).
 */
@RestController
@RequestMapping("/api/v1/delivery-assignments")
@Tag(name = "Delivery Assignments", description = "Endpoints for assigning and managing runners for doorstep deliveries")
public class DeliveryAssignmentController {

    private final DeliveryService deliveryService;

    public DeliveryAssignmentController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @GetMapping("/unassigned")
    @Operation(summary = "List Unassigned Doorstep Bookings", description = "Reception / Admin staff view confirmed doorstep delivery bookings awaiting runner assignment")
    public ResponseEntity<List<DeliveryBookingResponse>> listUnassignedBookings(
            @RequestParam("societyId") Long societyId,
            @RequestParam("staffId") Long staffId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN);
            SecurityUtils.validateSocietyAccess(principal, societyId);
            staffId = principal.userId();
        }
        List<DeliveryBookingResponse> bookings = deliveryService.listUnassignedBookings(societyId, staffId);
        return ResponseEntity.ok(bookings);
    }

    @GetMapping("/eligible-runners")
    @Operation(summary = "List Eligible Runners", description = "Reception / Admin staff view active delivery runners in the society")
    public ResponseEntity<List<RunnerDetailsResponse>> listEligibleRunners(
            @RequestParam("societyId") Long societyId,
            @RequestParam("staffId") Long staffId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN);
            SecurityUtils.validateSocietyAccess(principal, societyId);
            staffId = principal.userId();
        }
        List<RunnerDetailsResponse> runners = deliveryService.listEligibleRunners(societyId, staffId);
        return ResponseEntity.ok(runners);
    }

    @PostMapping
    @Operation(summary = "Assign Runner", description = "Assigns or reassigns an eligible runner to a confirmed doorstep booking")
    public ResponseEntity<DeliveryAssignmentResponse> assignRunner(
            @Valid @RequestBody AssignRunnerRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN);
            SecurityUtils.validateSocietyAccess(principal, request.societyId());
            if (!principal.userId().equals(request.assignedByUserId())) {
                throw new AccessDeniedException("Staff can only create assignments under their own authenticated identity");
            }
        }
        DeliveryAssignmentResponse response = deliveryService.assignRunner(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get Assignment Details", description = "Retrieves runner delivery assignment details")
    public ResponseEntity<DeliveryAssignmentResponse> getAssignmentDetails(
            @PathVariable("id") Long assignmentId,
            @RequestParam("societyId") Long societyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, societyId);
        }
        DeliveryAssignmentResponse response = deliveryService.getAssignmentDetails(assignmentId, societyId);
        return ResponseEntity.ok(response);
    }
}
