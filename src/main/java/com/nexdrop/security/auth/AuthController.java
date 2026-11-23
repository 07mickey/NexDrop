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

