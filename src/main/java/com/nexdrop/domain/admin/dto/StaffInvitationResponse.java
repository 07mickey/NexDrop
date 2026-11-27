package com.nexdrop.domain.admin.dto;

import com.nexdrop.domain.admin.model.InvitationStatus;
import com.nexdrop.domain.admin.model.InvitationType;
import com.nexdrop.domain.admin.model.StaffInvitation;
import com.nexdrop.domain.user.model.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "Response containing staff invitation metadata and one-time activation link")
public record StaffInvitationResponse(
        Long id,
        Long userId,
        String fullName,
        String email,
        String phoneNumber,
        UserRole role,
        InvitationStatus status,
        LocalDateTime expiresAt,
        LocalDateTime activatedAt,
        LocalDateTime revokedAt,
        LocalDateTime createdAt,
        String activationToken,
        String activationLink,
        String staffLoginId,
        InvitationType invitationType
) {
    public StaffInvitationResponse(Long id, Long userId, String fullName, String email, String phoneNumber,
                                   UserRole role, InvitationStatus status, LocalDateTime expiresAt,
                                   LocalDateTime activatedAt, LocalDateTime revokedAt, LocalDateTime createdAt,
                                   String activationToken, String activationLink) {
        this(id, userId, fullName, email, phoneNumber, role, status, expiresAt, activatedAt, revokedAt, createdAt,
                activationToken, activationLink, null, InvitationType.ACTIVATION);
    }

    public static StaffInvitationResponse fromEntity(StaffInvitation invitation) {
        return fromEntityWithToken(invitation, null, null);
    }

    public static StaffInvitationResponse fromEntityWithToken(StaffInvitation invitation, String rawToken, String link) {
        return new StaffInvitationResponse(
                invitation.getId(),
                invitation.getUser().getId(),
                invitation.getFullName(),
                invitation.getEmail(),
                invitation.getPhoneNumber(),
                invitation.getRole(),
                invitation.getStatus(),
                invitation.getExpiresAt(),
                invitation.getActivatedAt(),
                invitation.getRevokedAt(),
                invitation.getCreatedAt(),
                rawToken,
                link,
                invitation.getStaffLoginId() != null ? invitation.getStaffLoginId() : invitation.getUser().getStaffLoginId(),
                invitation.getInvitationType()
        );
    }
}
