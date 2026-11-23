package com.nexdrop.domain.delivery.controller;

import com.nexdrop.domain.delivery.dto.CreateBookingRequest;
import com.nexdrop.domain.delivery.dto.DeliveryBookingResponse;
import com.nexdrop.domain.delivery.dto.HandoverOtpResponse;
import com.nexdrop.domain.delivery.dto.RegenerateOtpRequest;
import com.nexdrop.domain.delivery.service.DeliveryService;
import com.nexdrop.domain.parcel.dto.ParcelResponse;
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
 * REST Controller for Delivery Booking operations.
 */
@RestController
@RequestMapping("/api/v1/delivery-bookings")
@Tag(name = "Delivery Bookings", description = "Endpoints for resident delivery bookings, parcel bundling, and OTP management")
public class DeliveryBookingController {

    private final DeliveryService deliveryService;

    public DeliveryBookingController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @GetMapping("/eligible-parcels")
    @Operation(summary = "Get Eligible Parcels for Booking", description = "Retrieves held or returned parcels available to bundle into a delivery booking")
    public ResponseEntity<List<ParcelResponse>> listEligibleParcels(
            @RequestParam("societyId") Long societyId,
            @RequestParam("residentId") Long residentId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, societyId);
            if (principal.role() == UserRole.RESIDENT) {
                residentId = principal.userId();
                societyId = principal.societyId();
            }
        }
        List<ParcelResponse> parcels = deliveryService.listEligibleParcels(societyId, residentId);
        return ResponseEntity.ok(parcels);
    }

    @PostMapping
    @Operation(summary = "Create Delivery Booking", description = "Creates a scheduled doorstep delivery or self-pickup booking with idempotency protection")
    public ResponseEntity<DeliveryBookingResponse> createBooking(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKeyHeader,
            @Valid @RequestBody CreateBookingRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, request.societyId());
            SecurityUtils.requireRoles(principal, UserRole.RESIDENT);
            if (!principal.userId().equals(request.residentId())) {
                throw new AccessDeniedException("Residents can only create bookings for their own account");
            }
        }
        DeliveryBookingResponse response = deliveryService.createBooking(request, idempotencyKeyHeader);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get Booking Details", description = "Retrieves booking details and bundled parcel statuses")
    public ResponseEntity<DeliveryBookingResponse> getBookingDetails(
            @PathVariable("id") Long bookingId,
            @RequestParam("societyId") Long societyId,
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam(value = "isStaff", defaultValue = "false") boolean isStaff) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, societyId);
            userId = principal.userId();
            isStaff = (principal.role() == UserRole.RECEPTION || principal.role() == UserRole.ADMIN);
        }
        DeliveryBookingResponse response = deliveryService.getBookingDetails(bookingId, societyId, userId, isStaff);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/resident")
    @Operation(summary = "List Resident Bookings", description = "Retrieves all bookings for the specified resident")
    public ResponseEntity<List<DeliveryBookingResponse>> listResidentBookings(
            @RequestParam("societyId") Long societyId,
            @RequestParam("residentId") Long residentId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, societyId);
            if (principal.role() == UserRole.RESIDENT) {
                residentId = principal.userId();
                societyId = principal.societyId();
            }
        }
        List<DeliveryBookingResponse> responses = deliveryService.listResidentBookings(societyId, residentId);
        return ResponseEntity.ok(responses);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel Booking", description = "Atomically cancels a confirmed delivery booking, releasing slot capacity and parcel locks")
    public ResponseEntity<DeliveryBookingResponse> cancelBooking(
            @PathVariable("id") Long bookingId,
            @RequestParam("societyId") Long societyId,
            @RequestParam(value = "residentId", required = false) Long residentId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, societyId);
            if (principal.role() == UserRole.RESIDENT) {
                residentId = principal.userId();
            }
        }
        DeliveryBookingResponse response = deliveryService.cancelBooking(bookingId, societyId, residentId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}/handover-otp")
    @Operation(summary = "Get Handover OTP", description = "Retrieves active Handover OTP credential metadata for an active booking")
    public ResponseEntity<HandoverOtpResponse> getHandoverOtp(
            @PathVariable("id") Long bookingId,
            @RequestParam("societyId") Long societyId,
            @RequestParam(value = "residentId", required = false) Long residentId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, societyId);
            if (principal.role() == UserRole.RESIDENT) {
                residentId = principal.userId();
            }
        }
        HandoverOtpResponse response = deliveryService.getHandoverOtp(bookingId, societyId, residentId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/handover-otp/regenerate")
    @Operation(summary = "Regenerate Handover OTP", description = "Generates a fresh OTP; requires staff supervisor override if currently locked")
    public ResponseEntity<HandoverOtpResponse> regenerateHandoverOtp(
            @PathVariable("id") Long bookingId,
            @Valid @RequestBody RegenerateOtpRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.validateSocietyAccess(principal, request.societyId());
            if (principal.role() == UserRole.RESIDENT && !principal.userId().equals(request.requestedByUserId())) {
                throw new AccessDeniedException("Residents can only regenerate OTP for their own booking");
            }
        }
        HandoverOtpResponse response = deliveryService.regenerateHandoverOtp(bookingId, request);
        return ResponseEntity.ok(response);
    }
}
