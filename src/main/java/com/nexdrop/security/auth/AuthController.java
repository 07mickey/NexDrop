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
        String identifier = request.resolveIdentifier();
        LoginRequest scopedRequest = new LoginRequest(identifier, identifier, request.password(), request.societyId(), com.nexdrop.domain.user.model.UserRole.RESIDENT);
        return ResponseEntity.ok(authService.login(scopedRequest, resolveClientIp(httpRequest)));
    }

    @PostMapping("/reception/login")
    @Operation(summary = "Reception Login", description = "Authenticates reception staff via Staff Login ID / phone number and password, enforcing RECEPTION role")
    public ResponseEntity<LoginResponse> receptionLogin(
            @Valid @RequestBody LoginRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        String identifier = request.resolveIdentifier();
        LoginRequest scopedRequest = new LoginRequest(identifier, identifier, request.password(), request.societyId(), com.nexdrop.domain.user.model.UserRole.RECEPTION);
        return ResponseEntity.ok(authService.login(scopedRequest, resolveClientIp(httpRequest)));
    }

    @PostMapping("/runner/login")
    @Operation(summary = "Runner Login", description = "Authenticates delivery runner via Staff Login ID / phone number and password, enforcing RUNNER role")
    public ResponseEntity<LoginResponse> runnerLogin(
            @Valid @RequestBody LoginRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        String identifier = request.resolveIdentifier();
        LoginRequest scopedRequest = new LoginRequest(identifier, identifier, request.password(), request.societyId(), com.nexdrop.domain.user.model.UserRole.RUNNER);
        return ResponseEntity.ok(authService.login(scopedRequest, resolveClientIp(httpRequest)));
    }

    @PostMapping("/admin/login")
    @Operation(summary = "Admin Login", description = "Authenticates administrator via phone number and password, enforcing ADMIN role")
    public ResponseEntity<LoginResponse> adminLogin(
            @Valid @RequestBody LoginRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        String identifier = request.resolveIdentifier();
        LoginRequest scopedRequest = new LoginRequest(identifier, identifier, request.password(), request.societyId(), com.nexdrop.domain.user.model.UserRole.ADMIN);
        return ResponseEntity.ok(authService.login(scopedRequest, resolveClientIp(httpRequest)));
    }

    @PostMapping("/platform/login")
    @Operation(summary = "Platform Super Admin Login", description = "Authenticates Platform Super Admin via email or phone, enforcing PLATFORM_SUPER_ADMIN role")
    public ResponseEntity<LoginResponse> platformLogin(
            @Valid @RequestBody LoginRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        return ResponseEntity.ok(authService.platformLogin(request, resolveClientIp(httpRequest)));
    }

    @PostMapping("/bootstrap/platform-super-admin")
    @Operation(summary = "Platform Super Admin Bootstrap", description = "Secure one-time bootstrap to create the initial Platform Super Admin account")
    public ResponseEntity<UserProfileResponse> bootstrapPlatformSuperAdmin(
            @Valid @RequestBody com.nexdrop.domain.platform.dto.PlatformBootstrapRequest request,
            @RequestHeader(value = "X-Platform-Bootstrap-Secret", required = false) String secretHeader,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        UserProfileResponse profile = authService.bootstrapPlatformSuperAdmin(request, secretHeader, resolveClientIp(httpRequest));
        return ResponseEntity.status(org.springframework.http.HttpStatus.CREATED).body(profile);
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

    @PostMapping("/invitation-details")
    @Operation(summary = "Get Staff Invitation Details", description = "Inspects single-use staff activation token for verification via POST body to avoid URL logging")
    public ResponseEntity<com.nexdrop.security.auth.dto.InvitationDetailsResponse> getInvitationDetails(
            @Valid @RequestBody com.nexdrop.security.auth.dto.TokenDetailsRequest request) {
        return ResponseEntity.ok(authService.getInvitationDetails(request.token()));
    }

    @PostMapping({"/activate-account", "/staff/activate"})
    @Operation(summary = "Activate Staff Account", description = "Activates a staff member account and establishes their password using a single-use token")
    public ResponseEntity<UserProfileResponse> activateAccount(
            @Valid @RequestBody com.nexdrop.security.auth.dto.ActivateAccountRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        UserProfileResponse profile = authService.activateStaffAccount(request, resolveClientIp(httpRequest));
        return ResponseEntity.ok(profile);
    }

    @PostMapping({"/staff/change-password", "/change-password"})
    @Operation(summary = "Change Staff Password", description = "Allows authenticated staff members to change their password securely")
    public ResponseEntity<UserProfileResponse> changeStaffPassword(
            @Valid @RequestBody com.nexdrop.security.auth.dto.ChangePasswordRequest request,
            @AuthenticationPrincipal NexDropPrincipal principal,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        if (principal == null) {
            throw new org.springframework.security.access.AccessDeniedException("Authentication required");
        }
        UserProfileResponse profile = authService.changeStaffPassword(principal.userId(), request.currentPassword(), request.newPassword(), resolveClientIp(httpRequest));
        return ResponseEntity.ok(profile);
    }

    @PostMapping("/staff/reset-password")
    @Operation(summary = "Reset Staff Password", description = "Resets a staff member's password using single-use reset code issued by Admin")
    public ResponseEntity<UserProfileResponse> resetStaffPassword(
            @Valid @RequestBody com.nexdrop.security.auth.dto.ResetPasswordWithCodeRequest request,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        UserProfileResponse profile = authService.consumeStaffPasswordReset(request, resolveClientIp(httpRequest));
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

