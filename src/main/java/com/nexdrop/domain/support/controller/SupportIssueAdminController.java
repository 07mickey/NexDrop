package com.nexdrop.domain.support.controller;

import com.nexdrop.domain.support.dto.*;
import com.nexdrop.domain.support.service.SupportIssueService;
import com.nexdrop.security.auth.NexDropPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/support-issues")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Society Admin Support Desk", description = "Endpoints for Society Admins to report issues to the Platform Owner")
public class SupportIssueAdminController {

    private final SupportIssueService supportIssueService;

    public SupportIssueAdminController(SupportIssueService supportIssueService) {
        this.supportIssueService = supportIssueService;
    }

    @PostMapping
    @Operation(summary = "Create Support Issue", description = "Society Admin submits a ticket to NexDrop platform operations")
    public ResponseEntity<SupportIssueResponse> createIssue(
            @Valid @RequestBody CreateSupportIssueRequest request,
            @AuthenticationPrincipal NexDropPrincipal principal) {
        SupportIssueResponse response = supportIssueService.createIssue(
                principal.societyId(),
                principal.userId(),
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @Operation(summary = "List Society Support Issues", description = "Lists tickets submitted by this society")
    public ResponseEntity<List<SupportIssueResponse>> listIssues(
            @AuthenticationPrincipal NexDropPrincipal principal) {
        return ResponseEntity.ok(supportIssueService.listSocietyIssues(principal.societyId()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get Support Issue Details", description = "Retrieves ticket thread and details without internal notes")
    public ResponseEntity<SupportIssueResponse> getIssue(
            @PathVariable Long id,
            @AuthenticationPrincipal NexDropPrincipal principal) {
        return ResponseEntity.ok(supportIssueService.getSocietyIssueDetails(principal.societyId(), id));
    }

    @PostMapping("/{id}/messages")
    @Operation(summary = "Add Message to Support Issue", description = "Society Admin adds a reply to an existing ticket")
    public ResponseEntity<SupportMessageResponse> addMessage(
            @PathVariable Long id,
            @Valid @RequestBody AddSupportMessageRequest request,
            @AuthenticationPrincipal NexDropPrincipal principal) {
        SupportMessageResponse response = supportIssueService.addMessageFromSociety(
                principal.societyId(),
                id,
                principal.userId(),
                request
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/{id}/reopen")
    @Operation(summary = "Reopen Resolved Support Issue", description = "Reopens a ticket if the problem persists")
    public ResponseEntity<SupportIssueResponse> reopenIssue(
            @PathVariable Long id,
            @AuthenticationPrincipal NexDropPrincipal principal) {
        return ResponseEntity.ok(supportIssueService.reopenIssueFromSociety(principal.societyId(), id, principal.userId()));
    }
}
