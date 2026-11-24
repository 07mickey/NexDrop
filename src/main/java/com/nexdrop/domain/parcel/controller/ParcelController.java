package com.nexdrop.domain.parcel.controller;

import com.nexdrop.domain.parcel.dto.*;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.service.ParcelService;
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
 * REST Controller for Parcel Management operations.
 * Binds caller identity to the authenticated NexDrop security principal
 * and enforces tenant society boundaries and role-based permissions.
 */
@RestController
@RequestMapping("/api/v1/parcels")
@Tag(name = "Parcel Management", description = "Endpoints for parcel registration, intake, tracking, and custody lifecycle")
public class ParcelController {

    private final ParcelService parcelService;

    public ParcelController(ParcelService parcelService) {
        this.parcelService = parcelService;
    }

    @PostMapping("/intake")
    @Operation(summary = "Register Received Parcel", description = "Reception registers newly received package and records physical intake into storage racks")
    public ResponseEntity<ParcelResponse> registerReceivedParcel(@Valid @RequestBody RegisterParcelRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN);
            SecurityUtils.validateSocietyAccess(principal, request.societyId());
            if (!principal.userId().equals(request.staffId())) {
                throw new AccessDeniedException("Staff can only register parcels under their own identity");
            }
        }
        ParcelResponse response = parcelService.registerReceivedParcel(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/expected")
    @Operation(summary = "Pre-register Expected Parcel", description = "Resident or staff pre-registers an incoming delivery before physical arrival")
    public ResponseEntity<ParcelResponse> preRegisterExpectedParcel(@Valid @RequestBody PreRegisterParcelRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, request.societyId());
            if (principal.role() == UserRole.RESIDENT && !principal.userId().equals(request.residentId())) {
                throw new AccessDeniedException("Residents can only pre-register parcels for themselves");
            }
        }
        ParcelResponse response = parcelService.preRegisterExpectedParcel(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/{id}/intake")
    @Operation(summary = "Record Intake of Expected Parcel", description = "Reception checks in an already pre-registered package into holding storage")
    public ResponseEntity<ParcelResponse> recordReceptionIntake(
            @PathVariable("id") Long parcelId,
            @Valid @RequestBody ParcelIntakeRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN);
            SecurityUtils.validateSocietyAccess(principal, request.societyId());
            if (!principal.userId().equals(request.staffId())) {
                throw new AccessDeniedException("Staff can only record intake under their own identity");
            }
        }
        ParcelResponse response = parcelService.recordReceptionIntake(parcelId, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/confirm-direct")
    @Operation(summary = "Confirm Direct Courier Delivery", description = "Resident confirms in-person receipt directly from courier at building entrance")
    public ResponseEntity<ParcelResponse> confirmDirectDelivery(
            @PathVariable("id") Long parcelId,
            @Valid @RequestBody DirectDeliveryConfirmRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RESIDENT);
            SecurityUtils.validateSocietyAccess(principal, request.societyId());
            if (!principal.userId().equals(request.residentId())) {
                throw new AccessDeniedException("Residents can only confirm direct deliveries for themselves");
            }
        }
        ParcelResponse response = parcelService.confirmDirectDelivery(parcelId, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/return-to-storage")
    @Operation(summary = "Return Undelivered Parcel to Storage", description = "Reception staff returns a failed or undelivered package to storage racks")
    public ResponseEntity<ParcelResponse> returnToStorage(
            @PathVariable("id") Long parcelId,
            @Valid @RequestBody ReturnToStorageRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN);
            SecurityUtils.validateSocietyAccess(principal, request.societyId());
            if (!principal.userId().equals(request.staffId())) {
                throw new AccessDeniedException("Staff can only return parcels under their own identity");
            }
        }
        ParcelResponse response = parcelService.returnToStorage(parcelId, request);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get Parcel Details", description = "Retrieves parcel details with strict resident and society isolation")
    public ResponseEntity<ParcelResponse> getParcelDetails(
            @PathVariable("id") Long parcelId,
            @RequestParam("societyId") Long societyId,
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam(value = "isStaff", defaultValue = "false") boolean isStaff) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, societyId);
            userId = principal.userId();
            isStaff = (principal.role() == UserRole.RECEPTION || principal.role() == UserRole.ADMIN);
        }
        ParcelResponse response = parcelService.getParcelDetails(parcelId, societyId, userId, isStaff);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/resident")
    @Operation(summary = "List Resident Parcels", description = "Retrieves all parcels belonging to the specified resident in their society")
    public ResponseEntity<List<ParcelResponse>> listResidentParcels(
            @RequestParam(value = "societyId", required = false) Long societyId,
            @RequestParam(value = "residentId", required = false) Long residentId,
            @RequestParam(value = "status", required = false) ParcelStatus status) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            if (societyId == null) {
                societyId = principal.societyId();
            }
            if (residentId == null) {
                residentId = principal.userId();
            }
            SecurityUtils.validateSocietyAccess(principal, societyId);
            if (principal.role() == UserRole.RESIDENT) {
                residentId = principal.userId();
                societyId = principal.societyId();
            }
        }
        if (societyId == null || residentId == null) {
            throw new IllegalArgumentException("societyId and residentId are required");
        }
        List<ParcelResponse> responses = parcelService.listResidentParcels(societyId, residentId, status);
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/society")
    @Operation(summary = "List Society Parcels (Staff)", description = "Reception and admin staff view and manage all parcels in their society with filters")
    public ResponseEntity<List<ParcelResponse>> listSocietyParcels(
            @RequestParam("societyId") Long societyId,
            @RequestParam("staffId") Long staffId,
            @RequestParam(value = "status", required = false) ParcelStatus status,
            @RequestParam(value = "unitId", required = false) Long unitId,
            @RequestParam(value = "trackingNumber", required = false) String trackingNumber) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN);
            SecurityUtils.validateSocietyAccess(principal, societyId);
            staffId = principal.userId();
        }
        List<ParcelResponse> responses = parcelService.listSocietyParcels(societyId, staffId, status, unitId, trackingNumber);
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Get Parcel Custody History", description = "Retrieves chronological append-only custody state transition audit trail")
    public ResponseEntity<List<ParcelHistoryResponse>> getParcelHistory(
            @PathVariable("id") Long parcelId,
            @RequestParam("societyId") Long societyId,
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam(value = "isStaff", defaultValue = "false") boolean isStaff) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, societyId);
            userId = principal.userId();
            isStaff = (principal.role() == UserRole.RECEPTION || principal.role() == UserRole.ADMIN);
        }
        List<ParcelHistoryResponse> responses = parcelService.getParcelHistory(parcelId, societyId, userId, isStaff);
        return ResponseEntity.ok(responses);
    }
}
