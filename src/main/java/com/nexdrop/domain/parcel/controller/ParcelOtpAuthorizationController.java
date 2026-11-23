package com.nexdrop.domain.parcel.controller;

import com.nexdrop.domain.parcel.dto.*;
import com.nexdrop.domain.parcel.service.ParcelOtpAuthorizationService;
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
@RequestMapping("/api/v1")
@Tag(name = "Resident Parcel Request & One-Time OTP Authorization", description = "Endpoints for resident parcel pre-registration with delivery OTP and reception one-time reveal grants")
public class ParcelOtpAuthorizationController {

    private final ParcelOtpAuthorizationService authorizationService;

    public ParcelOtpAuthorizationController(ParcelOtpAuthorizationService authorizationService) {
        this.authorizationService = authorizationService;
    }

    @PostMapping("/parcels/request")
    @Operation(summary = "Resident Registers Expected Parcel", description = "Resident registers an incoming delivery, specifies courier and details, and conditionally enables protected delivery OTP")
    public ResponseEntity<ParcelResponse> createParcelRequest(@Valid @RequestBody CreateParcelRequestDto request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        SecurityUtils.requireRoles(principal, UserRole.RESIDENT, UserRole.ADMIN);
        Long societyId = principal.societyId();
        Long residentId = principal.role() == UserRole.RESIDENT ? principal.userId() : (request.residentId() != null ? request.residentId() : principal.userId());

        ParcelResponse response = authorizationService.createParcelRequest(societyId, residentId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/parcels/{parcelId}/otp-authorizations/request")
    @Operation(summary = "Reception Requests OTP Access", description = "Front desk staff requests resident authorization to reveal delivery OTP for package intake")
    public ResponseEntity<OtpAuthorizationResponse> requestOtpAccess(
            @PathVariable("parcelId") Long parcelId,
            @RequestBody(required = false) RequestOtpAccessRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN);
        Long societyId = principal.societyId();
        Long staffId = principal.userId();

        OtpAuthorizationResponse response = authorizationService.requestOtpAccess(parcelId, societyId, staffId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PatchMapping("/parcels/{parcelId}/otp-authorizations/{authId}/approve")
    @Operation(summary = "Resident Approves OTP Access", description = "Resident approves front desk access request, granting a single-use 15-minute reveal window")
    public ResponseEntity<OtpAuthorizationResponse> approveOtpAccess(
            @PathVariable("parcelId") Long parcelId,
            @PathVariable("authId") Long authId,
            @RequestBody(required = false) RespondOtpAccessRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        SecurityUtils.requireRoles(principal, UserRole.RESIDENT, UserRole.ADMIN);
        Long societyId = principal.societyId();
        Long residentId = principal.userId();

        OtpAuthorizationResponse response = authorizationService.approveOtpAccess(parcelId, authId, societyId, residentId, request);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/parcels/{parcelId}/otp-authorizations/{authId}/deny")
    @Operation(summary = "Resident Denies OTP Access", description = "Resident rejects front desk access request")
    public ResponseEntity<OtpAuthorizationResponse> denyOtpAccess(
            @PathVariable("parcelId") Long parcelId,
            @PathVariable("authId") Long authId,
            @RequestBody(required = false) RespondOtpAccessRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        SecurityUtils.requireRoles(principal, UserRole.RESIDENT, UserRole.ADMIN);
        Long societyId = principal.societyId();
        Long residentId = principal.userId();

        OtpAuthorizationResponse response = authorizationService.denyOtpAccess(parcelId, authId, societyId, residentId, request);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/parcels/{parcelId}/otp-authorizations/{authId}/revoke")
    @Operation(summary = "Resident Revokes OTP Access", description = "Resident revokes an unused approved grant prior to consumption")
    public ResponseEntity<OtpAuthorizationResponse> revokeOtpAccess(
            @PathVariable("parcelId") Long parcelId,
            @PathVariable("authId") Long authId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        SecurityUtils.requireRoles(principal, UserRole.RESIDENT, UserRole.ADMIN);
        Long societyId = principal.societyId();
        Long residentId = principal.userId();

        OtpAuthorizationResponse response = authorizationService.revokeOtpAccess(parcelId, authId, societyId, residentId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/parcels/{parcelId}/otp-authorizations/{authId}/reveal")
    @Operation(summary = "Reception Reveals Delivery OTP (One-Time)", description = "Authorized staff member retrieves decrypted delivery OTP exactly once; grant is atomically consumed")
    public ResponseEntity<RevealOtpResponse> revealOtp(
            @PathVariable("parcelId") Long parcelId,
            @PathVariable("authId") Long authId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        SecurityUtils.requireRoles(principal, UserRole.RECEPTION);
        Long societyId = principal.societyId();
        Long staffId = principal.userId();

        RevealOtpResponse response = authorizationService.revealOtp(parcelId, authId, societyId, staffId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/parcels/{parcelId}/otp-authorizations/initial-reveal")
    @Operation(summary = "Reception Initial One-Time OTP Reveal", description = "Reception staff immediately reveals OTP without prior approval; initial reveal is atomically consumed")
    public ResponseEntity<RevealOtpResponse> revealInitialOtp(
            @PathVariable("parcelId") Long parcelId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        SecurityUtils.requireRoles(principal, UserRole.RECEPTION);
        Long societyId = principal.societyId();
        Long staffId = principal.userId();

        RevealOtpResponse response = authorizationService.revealInitialOtp(parcelId, societyId, staffId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/parcels/{parcelId}/otp-authorizations")
    @Operation(summary = "List Parcel OTP Authorizations", description = "Lists authorization history for a specific parcel without disclosing OTPs")
    public ResponseEntity<List<OtpAuthorizationResponse>> getParcelAuthorizations(
            @PathVariable("parcelId") Long parcelId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        Long societyId = principal.societyId();
        Long userId = principal.userId();
        UserRole role = principal.role();

        List<OtpAuthorizationResponse> responses = authorizationService.getParcelAuthorizations(parcelId, societyId, userId, role);
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/residents/me/otp-authorizations")
    @Operation(summary = "List My OTP Authorizations", description = "Resident retrieves pending and recent OTP authorization requests across all their parcels")
    public ResponseEntity<List<OtpAuthorizationResponse>> getMyAuthorizations() {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        SecurityUtils.requireRoles(principal, UserRole.RESIDENT, UserRole.ADMIN);
        Long societyId = principal.societyId();
        Long residentId = principal.userId();

        List<OtpAuthorizationResponse> responses = authorizationService.getResidentAuthorizations(societyId, residentId);
        return ResponseEntity.ok(responses);
    }
}
