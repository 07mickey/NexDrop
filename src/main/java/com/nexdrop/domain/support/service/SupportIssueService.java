package com.nexdrop.domain.support.service;

import com.nexdrop.domain.platform.model.PlatformAuditLog;
import com.nexdrop.domain.platform.repository.PlatformAuditLogRepository;
import com.nexdrop.domain.support.dto.*;
import com.nexdrop.domain.support.model.*;
import com.nexdrop.domain.support.repository.SupportIssueMessageRepository;
import com.nexdrop.domain.support.repository.SupportIssueRepository;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.util.*;

@Service
public class SupportIssueService {

    private static final Logger log = LoggerFactory.getLogger(SupportIssueService.class);
    private static final String UPLOAD_DIR = "uploads/support/";
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".pdf", ".txt", ".log");
    private static final long MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024; // 5 MB

    private final SupportIssueRepository supportIssueRepository;
    private final SupportIssueMessageRepository messageRepository;
    private final SocietyRepository societyRepository;
    private final UserRepository userRepository;
    private final PlatformAuditLogRepository platformAuditLogRepository;
    private final SecureRandom random = new SecureRandom();

    public SupportIssueService(
            SupportIssueRepository supportIssueRepository,
            SupportIssueMessageRepository messageRepository,
            SocietyRepository societyRepository,
            UserRepository userRepository,
            PlatformAuditLogRepository platformAuditLogRepository) {
        this.supportIssueRepository = supportIssueRepository;
        this.messageRepository = messageRepository;
        this.societyRepository = societyRepository;
        this.userRepository = userRepository;
        this.platformAuditLogRepository = platformAuditLogRepository;
    }

    /**
     * Society Admin submits a new support issue for their society.
     */
    @Transactional
    public SupportIssueResponse createIssue(Long societyId, Long reportedByUserId, CreateSupportIssueRequest request) {
        Society society = societyRepository.findById(societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));

        User reporter = userRepository.findById(reportedByUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Reporter user not found: " + reportedByUserId));

        // Enforce that reporter belongs to this society
        if (reporter.getSociety() == null || !reporter.getSociety().getId().equals(societyId)) {
            throw new IllegalArgumentException("User does not belong to the target society.");
        }

        String refNumber = generateUniqueReferenceNumber();
        String savedAttachmentPath = null;
        String originalFilename = null;

        if (request.attachmentBase64() != null && !request.attachmentBase64().isBlank()) {
            originalFilename = request.attachmentFilename();
            savedAttachmentPath = saveAttachment(request.attachmentBase64(), originalFilename);
        }

        SupportIssue issue = new SupportIssue(
                refNumber,
                society,
                reporter,
                request.title().trim(),
                request.description().trim(),
                request.category(),
                request.priority(),
                savedAttachmentPath,
                originalFilename
        );

        SupportIssue saved = supportIssueRepository.save(issue);
        log.info("Support issue created: [{}] for society [{}] by user [{}]",
                saved.getReferenceNumber(), societyId, reportedByUserId);

        return SupportIssueResponse.fromEntity(saved, Collections.emptyList());
    }

    /**
     * Lists issues for a specific society (Tenant-isolated for Society Admin).
     */
    @Transactional(readOnly = true)
    public List<SupportIssueResponse> listSocietyIssues(Long societyId) {
        return supportIssueRepository.findBySocietyIdOrderByCreatedAtDesc(societyId).stream()
                .map(issue -> SupportIssueResponse.fromEntity(issue, Collections.emptyList()))
                .toList();
    }

    /**
     * Gets a single issue by ID for a Society Admin (excludes internal notes).
     */
    @Transactional(readOnly = true)
    public SupportIssueResponse getSocietyIssueDetails(Long societyId, Long issueId) {
        SupportIssue issue = supportIssueRepository.findByIdAndSocietyId(issueId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Support issue not found or access denied: " + issueId));

        List<SupportMessageResponse> messages = messageRepository
                .findByIssueIdAndIsInternalNoteFalseOrderByCreatedAtAsc(issueId).stream()
                .map(SupportMessageResponse::fromEntity)
                .toList();

        return SupportIssueResponse.fromEntity(issue, messages);
    }

    /**
     * Society Admin adds a message/reply to an issue.
     */
    @Transactional
    public SupportMessageResponse addMessageFromSociety(Long societyId, Long issueId, Long senderUserId, AddSupportMessageRequest request) {
        SupportIssue issue = supportIssueRepository.findByIdAndSocietyId(issueId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Support issue not found or access denied: " + issueId));

        User sender = userRepository.findById(senderUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Sender not found: " + senderUserId));

        String savedAttachmentPath = null;
        String originalFilename = null;
        if (request.attachmentBase64() != null && !request.attachmentBase64().isBlank()) {
            originalFilename = request.attachmentFilename();
            savedAttachmentPath = saveAttachment(request.attachmentBase64(), originalFilename);
        }

        // Society admin messages are NEVER internal notes
        SupportIssueMessage msg = new SupportIssueMessage(
                issue,
                sender,
                sender.getRole().name(),
                request.message().trim(),
                false,
                savedAttachmentPath,
                originalFilename
        );

        // If ticket was waiting for response, advance back to in-progress
        if (issue.getStatus() == SupportIssueStatus.WAITING_FOR_RESPONSE) {
            issue.updateStatus(SupportIssueStatus.IN_PROGRESS);
            supportIssueRepository.save(issue);
        }

        SupportIssueMessage saved = messageRepository.save(msg);
        return SupportMessageResponse.fromEntity(saved);
    }

    /**
     * Society Admin reopens a resolved issue.
     */
    @Transactional
    public SupportIssueResponse reopenIssueFromSociety(Long societyId, Long issueId, Long senderUserId) {
        SupportIssue issue = supportIssueRepository.findByIdAndSocietyId(issueId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Support issue not found or access denied: " + issueId));

        User sender = userRepository.findById(senderUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Sender not found: " + senderUserId));

        issue.reopen();
        supportIssueRepository.save(issue);

        SupportIssueMessage msg = new SupportIssueMessage(
                issue,
                sender,
                sender.getRole().name(),
                "Ticket reopened by Society Administrator.",
                false,
                null,
                null
        );
        messageRepository.save(msg);

        return getSocietyIssueDetails(societyId, issueId);
    }

    // =========================================================================
    // PLATFORM SUPER ADMIN OPERATIONS
    // =========================================================================

    /**
     * Lists platform issues with filtering.
     */
    @Transactional(readOnly = true)
    public List<SupportIssueResponse> listPlatformIssues(Long societyId, SupportIssueStatus status, SupportIssuePriority priority) {
        return supportIssueRepository.findFiltered(societyId, status, priority).stream()
                .map(issue -> SupportIssueResponse.fromEntity(issue, Collections.emptyList()))
                .toList();
    }

    /**
     * Gets complete issue details for Platform Super Admin, including internal notes.
     */
    @Transactional(readOnly = true)
    public SupportIssueResponse getPlatformIssueDetails(Long issueId) {
        SupportIssue issue = supportIssueRepository.findById(issueId)
                .orElseThrow(() -> new ResourceNotFoundException("Support issue not found: " + issueId));

        List<SupportMessageResponse> messages = messageRepository
                .findByIssueIdOrderByCreatedAtAsc(issueId).stream()
                .map(SupportMessageResponse::fromEntity)
                .toList();

        return SupportIssueResponse.fromEntity(issue, messages);
    }

    /**
     * Platform Super Admin posts a reply or private internal note.
     */
    @Transactional
    public SupportMessageResponse addMessageFromPlatform(Long issueId, Long superAdminUserId, AddSupportMessageRequest request, String clientIp) {
        SupportIssue issue = supportIssueRepository.findById(issueId)
                .orElseThrow(() -> new ResourceNotFoundException("Support issue not found: " + issueId));

        User superAdmin = userRepository.findById(superAdminUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Super admin not found: " + superAdminUserId));

        String savedAttachmentPath = null;
        String originalFilename = null;
        if (request.attachmentBase64() != null && !request.attachmentBase64().isBlank()) {
            originalFilename = request.attachmentFilename();
            savedAttachmentPath = saveAttachment(request.attachmentBase64(), originalFilename);
        }

        SupportIssueMessage msg = new SupportIssueMessage(
                issue,
                superAdmin,
                "PLATFORM_SUPER_ADMIN",
                request.message().trim(),
                request.isInternalNote(),
                savedAttachmentPath,
                originalFilename
        );

        if (!request.isInternalNote() && issue.getStatus() == SupportIssueStatus.OPEN) {
            issue.updateStatus(SupportIssueStatus.WAITING_FOR_RESPONSE);
            supportIssueRepository.save(issue);
        }

        SupportIssueMessage saved = messageRepository.save(msg);

        platformAuditLogRepository.save(new PlatformAuditLog(
                superAdmin,
                request.isInternalNote() ? "SUPPORT_INTERNAL_NOTE_ADDED" : "SUPPORT_RESPONSE_POSTED",
                "SUPPORT_ISSUE",
                String.valueOf(issueId),
                (request.isInternalNote() ? "Added internal note" : "Posted response to ticket") + " " + issue.getReferenceNumber(),
                clientIp
        ));

        return SupportMessageResponse.fromEntity(saved);
    }

    /**
     * Platform Super Admin updates ticket status.
     */
    @Transactional
    public SupportIssueResponse updateIssueStatus(Long issueId, SupportIssueStatus newStatus, Long superAdminUserId, String clientIp) {
        SupportIssue issue = supportIssueRepository.findById(issueId)
                .orElseThrow(() -> new ResourceNotFoundException("Support issue not found: " + issueId));

        User superAdmin = userRepository.findById(superAdminUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Super admin not found: " + superAdminUserId));

        SupportIssueStatus oldStatus = issue.getStatus();
        issue.updateStatus(newStatus);
        SupportIssue saved = supportIssueRepository.save(issue);

        platformAuditLogRepository.save(new PlatformAuditLog(
                superAdmin,
                "SUPPORT_STATUS_UPDATED",
                "SUPPORT_ISSUE",
                String.valueOf(issueId),
                "Updated ticket " + issue.getReferenceNumber() + " status from " + oldStatus + " to " + newStatus,
                clientIp
        ));

        return getPlatformIssueDetails(saved.getId());
    }

    /**
     * Platform Super Admin resolves an issue with resolution notes.
     */
    @Transactional
    public SupportIssueResponse resolveIssue(Long issueId, ResolveSupportIssueRequest request, Long superAdminUserId, String clientIp) {
        SupportIssue issue = supportIssueRepository.findById(issueId)
                .orElseThrow(() -> new ResourceNotFoundException("Support issue not found: " + issueId));

        User superAdmin = userRepository.findById(superAdminUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Super admin not found: " + superAdminUserId));

        issue.resolve(superAdmin, request.resolutionNotes().trim());
        SupportIssue saved = supportIssueRepository.save(issue);

        // Add a resolution system message visible to the society
        SupportIssueMessage msg = new SupportIssueMessage(
                issue,
                superAdmin,
                "PLATFORM_SUPER_ADMIN",
                "Issue marked as RESOLVED.\nResolution Notes: " + request.resolutionNotes().trim(),
                false,
                null,
                null
        );
        messageRepository.save(msg);

        platformAuditLogRepository.save(new PlatformAuditLog(
                superAdmin,
                "SUPPORT_ISSUE_RESOLVED",
                "SUPPORT_ISSUE",
                String.valueOf(issueId),
                "Resolved ticket " + issue.getReferenceNumber() + " with notes: " + request.resolutionNotes().trim(),
                clientIp
        ));

        return getPlatformIssueDetails(saved.getId());
    }

    /**
     * Platform Super Admin reopens a closed/resolved issue.
     */
    @Transactional
    public SupportIssueResponse reopenIssueFromPlatform(Long issueId, Long superAdminUserId, String clientIp) {
        SupportIssue issue = supportIssueRepository.findById(issueId)
                .orElseThrow(() -> new ResourceNotFoundException("Support issue not found: " + issueId));

        User superAdmin = userRepository.findById(superAdminUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Super admin not found: " + superAdminUserId));

        issue.reopen();
        SupportIssue saved = supportIssueRepository.save(issue);

        SupportIssueMessage msg = new SupportIssueMessage(
                issue,
                superAdmin,
                "PLATFORM_SUPER_ADMIN",
                "Issue reopened by Platform Operations.",
                false,
                null,
                null
        );
        messageRepository.save(msg);

        platformAuditLogRepository.save(new PlatformAuditLog(
                superAdmin,
                "SUPPORT_ISSUE_REOPENED",
                "SUPPORT_ISSUE",
                String.valueOf(issueId),
                "Reopened ticket " + issue.getReferenceNumber(),
                clientIp
        ));

        return getPlatformIssueDetails(saved.getId());
    }

    private String generateUniqueReferenceNumber() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        while (true) {
            StringBuilder sb = new StringBuilder("ISS-");
            for (int i = 0; i < 6; i++) {
                sb.append(chars.charAt(random.nextInt(chars.length())));
            }
            String candidate = sb.toString();
            if (supportIssueRepository.findByReferenceNumber(candidate).isEmpty()) {
                return candidate;
            }
        }
    }

    private String saveAttachment(String base64Data, String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("Attachment filename is required.");
        }

        String cleanName = Paths.get(filename).getFileName().toString();
        String ext = "";
        int dotIdx = cleanName.lastIndexOf('.');
        if (dotIdx >= 0) {
            ext = cleanName.substring(dotIdx).toLowerCase();
        }

        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException("File type not allowed. Allowed extensions: " + ALLOWED_EXTENSIONS);
        }

        String payload = base64Data;
        int commaIdx = payload.indexOf(',');
        if (commaIdx >= 0) {
            payload = payload.substring(commaIdx + 1);
        }

        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(payload.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid Base64 attachment payload.");
        }

        if (bytes.length > MAX_FILE_SIZE_BYTES) {
            throw new IllegalArgumentException("Attachment exceeds maximum allowed size of 5 MB.");
        }

        try {
            Path targetDir = Paths.get(UPLOAD_DIR);
            if (!Files.exists(targetDir)) {
                Files.createDirectories(targetDir);
            }

            String storedFileName = UUID.randomUUID() + "_" + cleanName;
            Path filePath = targetDir.resolve(storedFileName).normalize();
            if (!filePath.startsWith(targetDir.normalize())) {
                throw new SecurityException("Invalid target path (path traversal attempt detected).");
            }

            Files.write(filePath, bytes);
            return filePath.toString();
        } catch (IOException e) {
            log.error("Failed to save attachment file", e);
            throw new RuntimeException("Failed to save attachment", e);
        }
    }
}
