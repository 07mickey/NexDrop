package com.nexdrop.domain.specialrequest.dto;

import com.nexdrop.domain.specialrequest.model.SpecialRequestStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateSpecialRequestStatusRequest(
        @NotNull(message = "Target status is required")
        SpecialRequestStatus status,

        @Size(max = 2000, message = "Staff notes cannot exceed 2000 characters")
        String staffNotes,

        @Size(max = 255, message = "Rejection reason cannot exceed 255 characters")
        String rejectionReason
) {
}
