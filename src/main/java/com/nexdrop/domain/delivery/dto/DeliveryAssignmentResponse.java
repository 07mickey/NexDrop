package com.nexdrop.domain.delivery.dto;

import com.nexdrop.domain.delivery.model.AssignmentStatus;
import com.nexdrop.domain.delivery.model.DeliveryAssignment;

import java.time.LocalDateTime;

/**
 * Response representing a runner delivery assignment.
 */
public record DeliveryAssignmentResponse(
        Long id,
        Long societyId,
        Long bookingId,
        Long runnerId,
        String runnerName,
        Long assignedByUserId,
        String assignedByUserName,
        AssignmentStatus status,
        LocalDateTime assignedAt,
        LocalDateTime completedAt
) {
    public static DeliveryAssignmentResponse fromEntity(DeliveryAssignment assignment) {
        if (assignment == null) {
            return null;
        }
        return new DeliveryAssignmentResponse(
                assignment.getId(),
                assignment.getSociety().getId(),
                assignment.getBooking().getId(),
                assignment.getRunner().getId(),
                assignment.getRunner().getFullName(),
                assignment.getAssignedByUser().getId(),
                assignment.getAssignedByUser().getFullName(),
                assignment.getStatus(),
                assignment.getAssignedAt(),
                assignment.getCompletedAt()
        );
    }
}

