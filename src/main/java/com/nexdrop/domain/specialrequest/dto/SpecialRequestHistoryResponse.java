package com.nexdrop.domain.specialrequest.dto;

import com.nexdrop.domain.specialrequest.model.SpecialRequestHistory;
import com.nexdrop.domain.specialrequest.model.SpecialRequestStatus;
import com.nexdrop.domain.user.model.UserRole;

import java.time.LocalDateTime;

public record SpecialRequestHistoryResponse(
        Long id,
        Long specialRequestId,
        SpecialRequestStatus previousStatus,
        SpecialRequestStatus newStatus,
        Long actorId,
        String actorName,
        UserRole actorRole,
        String notes,
        LocalDateTime createdAt
) {
    public static SpecialRequestHistoryResponse fromEntity(SpecialRequestHistory history) {
        return new SpecialRequestHistoryResponse(
                history.getId(),
                history.getSpecialRequest().getId(),
                history.getPreviousStatus(),
                history.getNewStatus(),
                history.getActor().getId(),
                history.getActor().getFullName(),
                history.getActorRole(),
                history.getNotes(),
                history.getCreatedAt()
        );
    }
}
