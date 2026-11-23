package com.nexdrop.domain.delivery.controller;

import com.nexdrop.domain.delivery.dto.DeliveryAttemptResponse;
import com.nexdrop.domain.delivery.dto.HandoverVerificationResult;
import com.nexdrop.domain.delivery.dto.RecordDeliveryFailureRequest;
import com.nexdrop.domain.delivery.dto.VerifyOtpAndDeliverRequest;
import com.nexdrop.domain.delivery.service.DeliveryService;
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

/**
 * REST Controller for Delivery Attempt and OTP Verification operations.
 */
@RestController
@RequestMapping("/api/v1/delivery-attempts")
@Tag(name = "Delivery Attempts", description = "Endpoints for recording doorstep visit outcomes and verifying Handover OTP credentials")
public class DeliveryAttemptController {

    private final DeliveryService deliveryService;
    private final OtpRateLimiter otpRateLimiter;

    public DeliveryAttemptController(DeliveryService deliveryService, OtpRateLimiter otpRateLimiter) {
        this.deliveryService = deliveryService;
        this.otpRateLimiter = otpRateLimiter;
    }

    @PostMapping("/record-failure")
    @Operation(summary = "Record Delivery Failure Visit", description = "Runners record a physical visit attempt where resident was unavailable or refused delivery")
    public ResponseEntity<DeliveryAttemptResponse> recordDeliveryFailure(
            @Valid @RequestBody RecordDeliveryFailureRequest request) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RUNNER, UserRole.ADMIN);
            SecurityUtils.validateSocietyAccess(principal, request.societyId());
            if (principal.role() == UserRole.RUNNER && !principal.userId().equals(request.runnerId())) {
                throw new AccessDeniedException("Runners can only record attempts under their own authenticated identity");
            }
        }

        DeliveryAttemptResponse response = deliveryService.recordDeliveryFailure(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/verify-otp")
    @Operation(summary = "Verify OTP and Complete Delivery", description = "Verifies resident Handover OTP and completes doorstep delivery execution atomically")
    public ResponseEntity<HandoverVerificationResult> verifyOtpAndDeliver(
            @Valid @RequestBody VerifyOtpAndDeliverRequest request,
            HttpServletRequest servletRequest) {
        NexDropPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal != null) {
            SecurityUtils.requireRoles(principal, UserRole.RUNNER, UserRole.ADMIN);
            SecurityUtils.validateSocietyAccess(principal, request.societyId());
            if (principal.role() == UserRole.RUNNER && !principal.userId().equals(request.runnerId())) {
                throw new AccessDeniedException("Runners can only verify OTP and complete deliveries under their own authenticated identity");
            }
        }

        // 1. Authorize assignment, booking, and runner alignment BEFORE consuming rate limit permits
        deliveryService.validateAssignmentAndBooking(
                request.assignmentId(), request.bookingId(), request.runnerId(), request.societyId());

        // 2. Consume rate limit permit atomically
        String clientIp = otpRateLimiter.resolveClientIp(servletRequest);
        otpRateLimiter.acquireVerificationPermit(clientIp, request.bookingId());

        HandoverVerificationResult result = deliveryService.verifyOtpAndCompleteDelivery(request);
        return ResponseEntity.ok(result);
    }
}
