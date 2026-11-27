package com.nexdrop.domain.platform.controller;

import com.nexdrop.domain.platform.dto.*;
import com.nexdrop.domain.platform.model.AdminPasswordRequestStatus;
import com.nexdrop.domain.platform.service.AdminPasswordRequestService;
import com.nexdrop.security.auth.NexDropPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class AdminPasswordRequestController {

    private final AdminPasswordRequestService service;

    public AdminPasswordRequestController(AdminPasswordRequestService service) {
        this.service = service;
    }

    @PostMapping("/api/v1/public/admin-password-requests")
    public ResponseEntity<AdminPasswordRequestSubmittedResponse> submit(
            @Valid @RequestBody SubmitAdminPasswordRequest payload) {
        return ResponseEntity.accepted().body(service.submit(payload));
    }

    @GetMapping("/api/v1/platform/admin-password-requests")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    public ResponseEntity<List<AdminPasswordRequestResponse>> list(
            @RequestParam(required = false) AdminPasswordRequestStatus status) {
        return ResponseEntity.ok(service.list(status));
    }

    @PostMapping("/api/v1/platform/admin-password-requests/{id}/issue-reset")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    public ResponseEntity<AdminPasswordRequestActionResponse> issueReset(
            @PathVariable Long id,
            @AuthenticationPrincipal NexDropPrincipal principal,
            HttpServletRequest request) {
        return ResponseEntity.ok(service.issueReset(id, principal.userId(), resolveClientIp(request)));
    }

    @PostMapping("/api/v1/platform/admin-password-requests/{id}/reject")
    @PreAuthorize("hasRole('PLATFORM_SUPER_ADMIN')")
    public ResponseEntity<AdminPasswordRequestActionResponse> reject(
            @PathVariable Long id,
            @Valid @RequestBody RejectAdminPasswordRequest payload,
            @AuthenticationPrincipal NexDropPrincipal principal,
            HttpServletRequest request) {
        return ResponseEntity.ok(service.reject(id, principal.userId(), payload.reason(), resolveClientIp(request)));
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddr() == null ? "127.0.0.1" : request.getRemoteAddr();
    }
}
