package com.nexdrop.security.auth.dto;

import com.nexdrop.domain.admin.model.InvitationType;
import com.nexdrop.domain.user.model.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "Safe public preview details for a pending staff invitation or password reset")
public record InvitationDetailsResponse(
        String fullName,
        String email,
        String phoneNumber,
        UserRole role,
        String societyName,
        LocalDateTime expiresAt,
        String staffLoginId,
        InvitationType invitationType
) {
    public InvitationDetailsResponse(String fullName, String email, String phoneNumber,
                                     UserRole role, String societyName, LocalDateTime expiresAt) {
        this(fullName, email, phoneNumber, role, societyName, expiresAt, null, InvitationType.ACTIVATION);
    }
}
