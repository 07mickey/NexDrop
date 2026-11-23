package com.nexdrop.domain.specialrequest.controller;

import com.nexdrop.domain.specialrequest.dto.CreateSpecialRequestRequest;
import com.nexdrop.domain.specialrequest.dto.SpecialRequestHistoryResponse;
import com.nexdrop.domain.specialrequest.dto.SpecialRequestResponse;
import com.nexdrop.domain.specialrequest.dto.UpdateSpecialRequestStatusRequest;
import com.nexdrop.domain.specialrequest.model.SpecialRequestStatus;
import com.nexdrop.domain.specialrequest.service.SpecialRequestService;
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

@RestController
@RequestMapping("/api/v1/special-requests")
@Tag(name = "Resident Special Handling Requests", description = "Backend persistence and lifecycle management for resident special parcel and handling requests")
public class SpecialRequestController {

    private final SpecialRequestService specialRequestService;

    public SpecialRequestController(SpecialRequestService specialRequestService) {
        this.specialRequestService = specialRequestService;
    }

    @PostMapping
    @Operation(summary = "Submit Special Handling Request", description = "Residents submit special handling needs (fragile, heavy lift, cold hold) to reception desk")
    public ResponseEntity<SpecialRequestResponse> createSpecialRequest(
            @Valid @RequestBody CreateSpecialRequestRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }
        SecurityUtils.requireRoles(principal, UserRole.RESIDENT, UserRole.ADMIN);

        SpecialRequestResponse response = specialRequestService.createSpecialRequest(
                principal.societyId(), principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/my")
    @Operation(summary = "List Authenticated Resident's Requests", description = "Retrieves all requests submitted by the logged-in resident")
    public ResponseEntity<List<SpecialRequestResponse>> listMyRequests() {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }
        SecurityUtils.requireRoles(principal, UserRole.RESIDENT, UserRole.ADMIN);

        List<SpecialRequestResponse> list = specialRequestService.getResidentRequests(
                principal.societyId(), principal.userId());
        return ResponseEntity.ok(list);
    }

    @GetMapping
    @Operation(summary = "Reception Request Inbox", description = "Front desk staff and administrators view incoming society requests with optional status filter")
    public ResponseEntity<List<SpecialRequestResponse>> listReceptionInbox(
            @RequestParam(value = "status", required = false) SpecialRequestStatus status) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }
        SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN, UserRole.RUNNER);

        List<SpecialRequestResponse> list = specialRequestService.getReceptionInbox(
                principal.societyId(), status);
        return ResponseEntity.ok(list);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get Special Request Details", description = "View individual request details with ownership and society boundary checks")
    public ResponseEntity<SpecialRequestResponse> getRequestDetails(
            @PathVariable("id") Long id) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }

        SpecialRequestResponse response = specialRequestService.getRequestDetails(
                id, principal.societyId(), principal.userId(), principal.role());
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Update Special Request Status", description = "Reception staff accepts, rejects, starts, or completes resident requests")
    public ResponseEntity<SpecialRequestResponse> updateRequestStatus(
            @PathVariable("id") Long id,
            @Valid @RequestBody UpdateSpecialRequestStatusRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }
        SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN, UserRole.RUNNER);

        SpecialRequestResponse response = specialRequestService.updateRequestStatus(
                id, principal.societyId(), principal.userId(), principal.role(), request);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/cancel")
    @Operation(summary = "Cancel Special Request", description = "Resident cancels their own pending or accepted special handling request")
    public ResponseEntity<SpecialRequestResponse> cancelRequest(
            @PathVariable("id") Long id,
            @RequestParam(value = "reason", required = false) String reason) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }
        SecurityUtils.requireRoles(principal, UserRole.RESIDENT, UserRole.ADMIN);

        SpecialRequestResponse response = specialRequestService.cancelRequest(
                id, principal.societyId(), principal.userId(), principal.role(), reason);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Get Request Lifecycle History", description = "View state transitions, staff responses, and audit records")
    public ResponseEntity<List<SpecialRequestHistoryResponse>> getRequestHistory(
            @PathVariable("id") Long id) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Authenticated principal with tenant association is required");
        }

        List<SpecialRequestHistoryResponse> list = specialRequestService.getRequestHistory(
                id, principal.societyId(), principal.userId(), principal.role());
        return ResponseEntity.ok(list);
    }
}
