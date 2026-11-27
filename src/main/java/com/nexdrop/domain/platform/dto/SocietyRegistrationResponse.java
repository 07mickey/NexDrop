package com.nexdrop.domain.platform.dto;

import com.nexdrop.domain.platform.model.RegistrationRequestStatus;
import com.nexdrop.domain.platform.model.SocietyRegistrationRequest;

import java.time.LocalDateTime;

public record SocietyRegistrationResponse(
        Long id,
        String societyName,
        String address,
        String city,
        String state,
        String pincode,
        String applicantName,
        String applicantPhone,
        String applicantEmail,
        Integer unitCount,
        String additionalNotes,
        RegistrationRequestStatus status,
        String rejectionReason,
        Long createdSocietyId,
        LocalDateTime submittedAt,
        LocalDateTime reviewedAt,
        String message,
        Long societyId,
        String societyCode,
        String societyStatus,
        Long adminUserId,
        String adminLoginId,
        String temporaryPassword,
        Boolean mustChangePassword
) {
    public SocietyRegistrationResponse(
            Long id,
            String societyName,
            String address,
            String city,
            String state,
            String pincode,
            String applicantName,
            String applicantPhone,
            String applicantEmail,
            Integer unitCount,
            String additionalNotes,
            RegistrationRequestStatus status,
            String rejectionReason,
            Long createdSocietyId,
            LocalDateTime submittedAt,
            LocalDateTime reviewedAt,
            String message) {
        this(id, societyName, address, city, state, pincode, applicantName, applicantPhone, applicantEmail,
                unitCount, additionalNotes, status, rejectionReason, createdSocietyId, submittedAt, reviewedAt,
                message, createdSocietyId, null, status != null ? status.name() : null, null, null, null, false);
    }

    public static SocietyRegistrationResponse fromEntity(SocietyRegistrationRequest req, String message) {
        return new SocietyRegistrationResponse(
                req.getId(),
                req.getSocietyName(),
                req.getAddress(),
                req.getCity(),
                req.getState(),
                req.getPincode(),
                req.getApplicantName(),
                req.getApplicantPhone(),
                req.getApplicantEmail(),
                req.getUnitCount(),
                req.getAdditionalNotes(),
                req.getStatus(),
                req.getRejectionReason(),
                req.getCreatedSociety() != null ? req.getCreatedSociety().getId() : null,
                req.getCreatedAt(),
                req.getReviewedAt(),
                message
        );
    }

    public static SocietyRegistrationResponse fromEntity(SocietyRegistrationRequest req) {
        return fromEntity(req, null);
    }
}
