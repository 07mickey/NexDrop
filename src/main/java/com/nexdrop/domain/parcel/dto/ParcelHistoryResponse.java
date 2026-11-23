package com.nexdrop.domain.parcel.dto;

import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.user.model.UserRole;
import java.time.LocalDateTime;

/**
 * Response DTO representing an entry in the immutable parcel custody audit history.
 */
public record ParcelHistoryResponse(
        Long id,
        Long parcelId,
        ParcelStatus fromStatus,
        ParcelStatus toStatus,
        Long actorId,
        String actorName,
        UserRole actorRole,
        String actionDescription,
        LocalDateTime createdAt
) {
}

