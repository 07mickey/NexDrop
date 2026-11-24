package com.nexdrop.security.auth;

import com.nexdrop.security.auth.dto.LoginRequest;
import com.nexdrop.security.auth.dto.LoginResponse;
import com.nexdrop.security.auth.dto.UserProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * REST Controller for User Authentication and Profile endpoints.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Endpoints for user login and authenticated profile retrieval")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(summary = "User Login", description = "Authenticates user via phone number and password, returning JWT access token")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        String clientIp = resolveClientIp(httpRequest);
        LoginResponse response = authService.login(request, clientIp);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/resident/login")
    @Operation(summary = "Resident Login", description = "Authenticates resident via phone number and password, enforcing RESIDENT role")
    public ResponseEntity<LoginResponse> residentLogin(
            @Valid @RequestBody LoginRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        LoginRequest scopedRequest = new LoginRequest(request.phoneNumber(), request.password(), request.societyId(), com.nexdrop.domain.user.model.UserRole.RESIDENT);
        return ResponseEntity.ok(authService.login(scopedRequest, resolveClientIp(httpRequest)));
    }

    @PostMapping("/reception/login")
    @Operation(summary = "Reception Login", description = "Authenticates reception staff via phone number and password, enforcing RECEPTION role")
    public ResponseEntity<LoginResponse> receptionLogin(
            @Valid @RequestBody LoginRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        LoginRequest scopedRequest = new LoginRequest(request.phoneNumber(), request.password(), request.societyId(), com.nexdrop.domain.user.model.UserRole.RECEPTION);
        return ResponseEntity.ok(authService.login(scopedRequest, resolveClientIp(httpRequest)));
    }

    @PostMapping("/runner/login")
    @Operation(summary = "Runner Login", description = "Authenticates delivery runner via phone number and password, enforcing RUNNER role")
    public ResponseEntity<LoginResponse> runnerLogin(
            @Valid @RequestBody LoginRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        LoginRequest scopedRequest = new LoginRequest(request.phoneNumber(), request.password(), request.societyId(), com.nexdrop.domain.user.model.UserRole.RUNNER);
        return ResponseEntity.ok(authService.login(scopedRequest, resolveClientIp(httpRequest)));
    }

    @PostMapping("/admin/login")
    @Operation(summary = "Admin Login", description = "Authenticates administrator via phone number and password, enforcing ADMIN role")
    public ResponseEntity<LoginResponse> adminLogin(
            @Valid @RequestBody LoginRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        LoginRequest scopedRequest = new LoginRequest(request.phoneNumber(), request.password(), request.societyId(), com.nexdrop.domain.user.model.UserRole.ADMIN);
        return ResponseEntity.ok(authService.login(scopedRequest, resolveClientIp(httpRequest)));
    }

    @PostMapping("/register")
    @Operation(summary = "Resident Registration", description = "Allows residents to register an account in their society, always assigning RESIDENT role")
    public ResponseEntity<UserProfileResponse> registerResident(
            @Valid @RequestBody com.nexdrop.security.auth.dto.ResidentRegistrationRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        UserProfileResponse profile = authService.registerResident(request, resolveClientIp(httpRequest));
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED).body(profile);
    }

    @PostMapping("/bootstrap/admin")
    @Operation(summary = "Initial Admin Bootstrap", description = "Secure one-time bootstrap to create the first society administrator account")
    public ResponseEntity<UserProfileResponse> bootstrapAdmin(
            @Valid @RequestBody com.nexdrop.security.auth.dto.AdminBootstrapRequest request,
            @RequestHeader(value = "X-Bootstrap-Secret", required = false) String secretHeader,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        UserProfileResponse profile = authService.bootstrapAdmin(request, secretHeader, resolveClientIp(httpRequest));
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED).body(profile);
    }

    @GetMapping("/invitation-details")
    @Operation(summary = "Get Staff Invitation Details", description = "Inspects single-use staff activation token for verification")
    public ResponseEntity<com.nexdrop.security.auth.dto.InvitationDetailsResponse> getInvitationDetails(
            @RequestParam("token") String token) {
        return ResponseEntity.ok(authService.getInvitationDetails(token));
    }

    @PostMapping("/activate-account")
    @Operation(summary = "Activate Staff Account", description = "Activates a staff member account and establishes their password using a single-use token")
    public ResponseEntity<UserProfileResponse> activateAccount(
            @Valid @RequestBody com.nexdrop.security.auth.dto.ActivateAccountRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        UserProfileResponse profile = authService.activateStaffAccount(request, resolveClientIp(httpRequest));
        return ResponseEntity.ok(profile);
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

    @GetMapping("/me")
    @Operation(summary = "Get Authenticated Profile", description = "Retrieves the profile of the currently authenticated security principal")
    public ResponseEntity<UserProfileResponse> getCurrentUser(
            @AuthenticationPrincipal NexDropPrincipal principal) {
        UserProfileResponse profile = authService.getCurrentUserProfile(principal);
        return ResponseEntity.ok(profile);
    }
}

