package com.nexdrop.domain.delegation.controller;

import com.nexdrop.domain.delegation.dto.CourierOtpDelegationResponse;
import com.nexdrop.domain.delegation.dto.DelegateCourierOtpRequest;
import com.nexdrop.domain.delegation.dto.RecoverCourierOtpResponse;
import com.nexdrop.domain.delegation.service.CourierOtpDelegationService;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.security.auth.NexDropPrincipal;
import com.nexdrop.security.auth.OtpRateLimiter;
import com.nexdrop.security.auth.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/parcels/{parcelId}")
@Tag(name = "Shopping Delivery OTP Delegation", description = "Secure AES-256-GCM delegation of commercial courier OTPs (Amazon, Flipkart, Myntra, etc.) for gate reception")
public class CourierOtpDelegationController {

    private final CourierOtpDelegationService delegationService;
    private final OtpRateLimiter otpRateLimiter;

    public CourierOtpDelegationController(
            CourierOtpDelegationService delegationService,
            OtpRateLimiter otpRateLimiter) {
        this.delegationService = delegationService;
        this.otpRateLimiter = otpRateLimiter;
    }

    @PostMapping("/delegate-courier-otp")
    @Operation(summary = "Delegate Shopping Delivery OTP", description = "Resident authorizes front desk staff to sign for incoming courier delivery using shopping app PIN")
    public ResponseEntity<CourierOtpDelegationResponse> delegateCourierOtp(
            @PathVariable("parcelId") Long parcelId,
            @RequestParam(value = "societyId", required = false) Long clientSocietyId,
            @Valid @RequestBody DelegateCourierOtpRequest request,
            HttpServletRequest servletRequest) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        SecurityUtils.requireRoles(principal, UserRole.RESIDENT, UserRole.ADMIN);
        Long trustedSocietyId = principal.societyId();
        if (clientSocietyId != null && !trustedSocietyId.equals(clientSocietyId)) {
            throw new AccessDeniedException("Access denied: Client-supplied society ID does not match authenticated tenant association");
        }

        Long residentId = principal.role() == UserRole.RESIDENT ? principal.userId() : null;

        // 1. Authorize ownership and existence BEFORE consuming rate limit permits
        delegationService.validateResidentParcelOwnership(parcelId, trustedSocietyId, residentId);

        // 2. Consume rate limit permit atomically
        String clientIp = otpRateLimiter.resolveClientIp(servletRequest);
        otpRateLimiter.acquireDelegationPermit(clientIp, parcelId, residentId);

        CourierOtpDelegationResponse response = delegationService.delegateCourierOtp(parcelId, trustedSocietyId, residentId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/courier-otp-status")
    @Operation(summary = "Get Shopping Delivery OTP Status", description = "Checks whether a shopping OTP has been authorized without exposing the plaintext OTP")
    public ResponseEntity<CourierOtpDelegationResponse> getDelegationStatus(
            @PathVariable("parcelId") Long parcelId,
            @RequestParam(value = "societyId", required = false) Long clientSocietyId) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        Long trustedSocietyId = principal.societyId();
        if (clientSocietyId != null && !trustedSocietyId.equals(clientSocietyId)) {
            throw new AccessDeniedException("Access denied: Client-supplied society ID does not match authenticated tenant association");
        }

        Long userId = principal.role() == UserRole.RESIDENT ? principal.userId() : null;
        return delegationService.getDelegationStatus(parcelId, trustedSocietyId, userId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.noContent().build());
    }

    @PostMapping("/recover-courier-otp")
    @Operation(summary = "Recover Shopping Delivery OTP (Staff Only)", description = "Reception staff retrieves decrypted shopping OTP at gate for commercial intake")
    public ResponseEntity<RecoverCourierOtpResponse> recoverCourierOtp(
            @PathVariable("parcelId") Long parcelId,
            @RequestParam(value = "societyId", required = false) Long clientSocietyId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Terminal-Device-Id", required = false) String terminalDeviceId,
            HttpServletRequest servletRequest) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null || principal.userId() == null || principal.societyId() == null) {
            throw new AccessDeniedException("Access denied: Authenticated principal with valid tenant association is required");
        }

        SecurityUtils.requireRoles(principal, UserRole.RECEPTION, UserRole.ADMIN);
        Long trustedSocietyId = principal.societyId();
        if (clientSocietyId != null && !trustedSocietyId.equals(clientSocietyId)) {
            throw new AccessDeniedException("Access denied: Client-supplied society ID does not match authenticated tenant association");
        }

        // 1. Authorize existence and society tenancy BEFORE consuming rate limit permits
        delegationService.validateParcelInSociety(parcelId, trustedSocietyId);

        // 2. Consume rate limit permit atomically
        String clientIp = otpRateLimiter.resolveClientIp(servletRequest);
        Long staffId = principal.userId();
        otpRateLimiter.acquireRecoveryPermit(clientIp, parcelId, staffId);

        RecoverCourierOtpResponse response = delegationService.recoverCourierOtp(parcelId, trustedSocietyId, staffId, idempotencyKey, terminalDeviceId);
        return ResponseEntity.ok(response);
    }
}
