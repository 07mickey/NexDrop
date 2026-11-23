package com.nexdrop.domain.specialrequest.service;

import com.nexdrop.domain.notification.model.NotificationType;
import com.nexdrop.domain.notification.service.NotificationService;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.specialrequest.dto.CreateSpecialRequestRequest;
import com.nexdrop.domain.specialrequest.dto.SpecialRequestHistoryResponse;
import com.nexdrop.domain.specialrequest.dto.SpecialRequestResponse;
import com.nexdrop.domain.specialrequest.dto.UpdateSpecialRequestStatusRequest;
import com.nexdrop.domain.specialrequest.exception.InvalidSpecialRequestStateException;
import com.nexdrop.domain.specialrequest.exception.SpecialRequestNotFoundException;
import com.nexdrop.domain.specialrequest.model.SpecialRequest;
import com.nexdrop.domain.specialrequest.model.SpecialRequestHistory;
import com.nexdrop.domain.specialrequest.model.SpecialRequestStatus;
import com.nexdrop.domain.specialrequest.repository.SpecialRequestHistoryRepository;
import com.nexdrop.domain.specialrequest.repository.SpecialRequestRepository;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class SpecialRequestService {

    private static final Logger log = LoggerFactory.getLogger(SpecialRequestService.class);

    private final SpecialRequestRepository specialRequestRepository;
    private final SpecialRequestHistoryRepository historyRepository;
    private final SocietyRepository societyRepository;
    private final UserRepository userRepository;
    private final ParcelRepository parcelRepository;
    private final NotificationService notificationService;

    public SpecialRequestService(
            SpecialRequestRepository specialRequestRepository,
            SpecialRequestHistoryRepository historyRepository,
            SocietyRepository societyRepository,
            UserRepository userRepository,
            ParcelRepository parcelRepository,
            NotificationService notificationService) {
        this.specialRequestRepository = specialRequestRepository;
        this.historyRepository = historyRepository;
        this.societyRepository = societyRepository;
        this.userRepository = userRepository;
        this.parcelRepository = parcelRepository;
        this.notificationService = notificationService;
    }

    @Transactional
    public SpecialRequestResponse createSpecialRequest(
            Long societyId, Long residentId, CreateSpecialRequestRequest request) {
        Society society = societyRepository.findById(societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));

        User resident = userRepository.findById(residentId)
                .orElseThrow(() -> new ResourceNotFoundException("Resident user not found: " + residentId));

        if (!resident.getSociety().getId().equals(societyId)) {
            throw new AccessDeniedException("Resident does not belong to society: " + societyId);
        }

        ApartmentUnit unit = resident.getUnit();
        if (unit == null) {
            throw new IllegalArgumentException("Resident must have an assigned apartment unit to submit special handling requests");
        }

        Parcel parcel = null;
        if (request.parcelId() != null) {
            parcel = parcelRepository.findByIdAndSocietyId(request.parcelId(), societyId)
                    .orElseThrow(() -> new ResourceNotFoundException("Parcel not found: " + request.parcelId()));

            if (parcel.getResident() == null || !parcel.getResident().getId().equals(residentId)) {
                throw new AccessDeniedException("Residents can only link special handling requests to their own parcels");
            }
        }

        SpecialRequest specialRequest = new SpecialRequest(
                society, resident, unit, parcel,
                request.category(), request.description().trim(), request.priority()
        );

        SpecialRequest saved = specialRequestRepository.save(specialRequest);

        // Record initial history
        SpecialRequestHistory history = new SpecialRequestHistory(
                saved, society, null, SpecialRequestStatus.PENDING,
                resident, UserRole.RESIDENT, "Special request submitted by resident"
        );
        historyRepository.save(history);

        // Dispatch in-app notification to resident
        String parcelText = parcel != null ? " for parcel " + parcel.getTrackingNumber() : "";
        notificationService.createNotification(
                society, resident, parcel,
                NotificationType.SPECIAL_REQUEST_SUBMITTED,
                "Special Request Submitted (#SR-" + saved.getId() + ")",
                "Your request for " + saved.getCategory().getDisplayName() + parcelText + " has been sent to reception.",
                Map.of("requestId", saved.getId(), "status", saved.getStatus().name())
        );

        // Broadcast real-time SSE event to all active reception staff in this society
        notificationService.broadcastToRole(
                society, UserRole.RECEPTION, parcel,
                NotificationType.SPECIAL_REQUEST_SUBMITTED,
                "New Special Request (#SR-" + saved.getId() + ")",
                "Flat " + unit.getUnitNumber() + " requested " + saved.getCategory().getDisplayName() + ".",
                Map.of(
                        "requestId", saved.getId(),
                        "status", saved.getStatus().name(),
                        "priority", saved.getPriority().name(),
                        "unitNumber", unit.getUnitNumber(),
                        "category", saved.getCategory().name()
                )
        );

        log.info("Resident [{}] submitted special request [{}] category [{}] in society [{}]",
                residentId, saved.getId(), saved.getCategory(), societyId);

        return SpecialRequestResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public List<SpecialRequestResponse> getResidentRequests(Long societyId, Long residentId) {
        return specialRequestRepository.findBySocietyIdAndResidentIdOrderByCreatedAtDesc(societyId, residentId)
                .stream()
                .map(SpecialRequestResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public SpecialRequestResponse getRequestDetails(Long requestId, Long societyId, Long userId, UserRole role) {
        SpecialRequest req = specialRequestRepository.findById(requestId)
                .orElseThrow(() -> new SpecialRequestNotFoundException("Special request not found: " + requestId));

        if (!req.getSociety().getId().equals(societyId)) {
            throw new AccessDeniedException("Access denied: Special request belongs to another society");
        }

        if (role == UserRole.RESIDENT && !req.getResident().getId().equals(userId)) {
            throw new AccessDeniedException("Access denied: You can only view your own special handling requests");
        }

        return SpecialRequestResponse.fromEntity(req);
    }

    @Transactional
    public SpecialRequestResponse cancelRequest(Long requestId, Long societyId, Long userId, UserRole role, String reason) {
        SpecialRequest req = specialRequestRepository.findById(requestId)
                .orElseThrow(() -> new SpecialRequestNotFoundException("Special request not found: " + requestId));

        if (!req.getSociety().getId().equals(societyId)) {
            throw new AccessDeniedException("Access denied: Special request belongs to another society");
        }

        if (role == UserRole.RESIDENT && !req.getResident().getId().equals(userId)) {
            throw new AccessDeniedException("Access denied: You can only cancel your own special handling requests");
        }

        User actor = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));

        SpecialRequestStatus previousStatus = req.getStatus();
        String cancelNotes = reason != null && !reason.isBlank() ? reason.trim() : "Cancelled by user";
        req.cancel(actor, cancelNotes);
        SpecialRequest saved = specialRequestRepository.save(req);

        // Record history
        SpecialRequestHistory history = new SpecialRequestHistory(
                saved, req.getSociety(), previousStatus, SpecialRequestStatus.CANCELLED,
                actor, role, cancelNotes
        );
        historyRepository.save(history);

        // Notification
        notificationService.createNotification(
                req.getSociety(), req.getResident(), req.getParcel(),
                NotificationType.SPECIAL_REQUEST_CANCELLED,
                "Special Request Cancelled (#SR-" + saved.getId() + ")",
                "Your request for " + saved.getCategory().getDisplayName() + " has been cancelled.",
                Map.of("requestId", saved.getId(), "status", saved.getStatus().name())
        );

        // Broadcast to reception desk
        notificationService.broadcastToRole(
                req.getSociety(), UserRole.RECEPTION, req.getParcel(),
                NotificationType.SPECIAL_REQUEST_CANCELLED,
                "Special Request Cancelled (#SR-" + saved.getId() + ")",
                "Request #SR-" + saved.getId() + " was cancelled by resident.",
                Map.of("requestId", saved.getId(), "status", saved.getStatus().name())
        );

        return SpecialRequestResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public List<SpecialRequestResponse> getReceptionInbox(Long societyId, SpecialRequestStatus filterStatus) {
        List<SpecialRequest> requests;
        if (filterStatus != null) {
            requests = specialRequestRepository.findBySocietyIdAndStatusOrderByCreatedAtDesc(societyId, filterStatus);
        } else {
            requests = specialRequestRepository.findBySocietyIdOrderByCreatedAtDesc(societyId);
        }
        return requests.stream()
                .map(SpecialRequestResponse::fromEntity)
                .toList();
    }

    @Transactional
    public SpecialRequestResponse updateRequestStatus(
            Long requestId, Long societyId, Long staffId, UserRole staffRole, UpdateSpecialRequestStatusRequest updateReq) {
        SpecialRequest req = specialRequestRepository.findById(requestId)
                .orElseThrow(() -> new SpecialRequestNotFoundException("Special request not found: " + requestId));

        if (!req.getSociety().getId().equals(societyId)) {
            throw new AccessDeniedException("Access denied: Special request belongs to another society");
        }

        User staff = userRepository.findById(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff user not found: " + staffId));

        if (staffRole != UserRole.RECEPTION && staffRole != UserRole.ADMIN && staffRole != UserRole.RUNNER) {
            throw new AccessDeniedException("Insufficient role to update special request status");
        }

        SpecialRequestStatus previousStatus = req.getStatus();
        SpecialRequestStatus targetStatus = updateReq.status();

        NotificationType notificationType;
        switch (targetStatus) {
            case ACCEPTED -> {
                req.accept(staff, updateReq.staffNotes());
                notificationType = NotificationType.SPECIAL_REQUEST_ACCEPTED;
                notificationService.createNotification(
                        req.getSociety(), req.getResident(), req.getParcel(),
                        notificationType,
                        "Special Request Accepted (#SR-" + req.getId() + ")",
                        "Reception accepted your " + req.getCategory().getDisplayName() + " request."
                                + (updateReq.staffNotes() != null ? " Note: " + updateReq.staffNotes().trim() : ""),
                        Map.of("requestId", req.getId(), "status", targetStatus.name())
                );
            }
            case REJECTED -> {
                req.reject(staff, updateReq.rejectionReason());
                notificationType = NotificationType.SPECIAL_REQUEST_REJECTED;
                notificationService.createNotification(
                        req.getSociety(), req.getResident(), req.getParcel(),
                        notificationType,
                        "Special Request Declined (#SR-" + req.getId() + ")",
                        "Your request could not be fulfilled: " + updateReq.rejectionReason().trim(),
                        Map.of("requestId", req.getId(), "status", targetStatus.name())
                );
            }
            case IN_PROGRESS -> {
                req.markInProgress(staff, updateReq.staffNotes());
                notificationType = NotificationType.SPECIAL_REQUEST_IN_PROGRESS;
                notificationService.createNotification(
                        req.getSociety(), req.getResident(), req.getParcel(),
                        notificationType,
                        "Special Request In Progress (#SR-" + req.getId() + ")",
                        "Your request for " + req.getCategory().getDisplayName() + " is now being handled by staff.",
                        Map.of("requestId", req.getId(), "status", targetStatus.name())
                );
            }
            case COMPLETED -> {
                req.complete(staff, updateReq.staffNotes());
                notificationType = NotificationType.SPECIAL_REQUEST_COMPLETED;
                notificationService.createNotification(
                        req.getSociety(), req.getResident(), req.getParcel(),
                        notificationType,
                        "Special Request Completed (#SR-" + req.getId() + ")",
                        "Your special request (#SR-" + req.getId() + ") has been successfully fulfilled.",
                        Map.of("requestId", req.getId(), "status", targetStatus.name())
                );
            }
            default -> throw new InvalidSpecialRequestStateException("Invalid target status for reception update: " + targetStatus);
        }

        SpecialRequest saved = specialRequestRepository.save(req);

        // Record history log
        String historyNote = updateReq.rejectionReason() != null ? updateReq.rejectionReason() : updateReq.staffNotes();
        SpecialRequestHistory history = new SpecialRequestHistory(
                saved, req.getSociety(), previousStatus, targetStatus,
                staff, staffRole, historyNote
        );
        historyRepository.save(history);

        // Broadcast to reception desk staff so all inboxes sync in real time
        notificationService.broadcastToRole(
                req.getSociety(), UserRole.RECEPTION, req.getParcel(),
                notificationType,
                "Special Request Updated (#SR-" + req.getId() + ")",
                "Request #SR-" + req.getId() + " updated to " + targetStatus.name(),
                Map.of("requestId", req.getId(), "status", targetStatus.name())
        );

        log.info("Special request [{}] transitioned from [{}] to [{}] by staff [{}]",
                requestId, previousStatus, targetStatus, staffId);

        return SpecialRequestResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public List<SpecialRequestHistoryResponse> getRequestHistory(Long requestId, Long societyId, Long userId, UserRole role) {
        SpecialRequest req = specialRequestRepository.findById(requestId)
                .orElseThrow(() -> new SpecialRequestNotFoundException("Special request not found: " + requestId));

        if (!req.getSociety().getId().equals(societyId)) {
            throw new AccessDeniedException("Access denied: Special request belongs to another society");
        }

        if (role == UserRole.RESIDENT && !req.getResident().getId().equals(userId)) {
            throw new AccessDeniedException("Access denied: You can only view history for your own requests");
        }

        return historyRepository.findBySpecialRequestIdAndSocietyIdOrderByCreatedAtAsc(requestId, societyId)
                .stream()
                .map(SpecialRequestHistoryResponse::fromEntity)
                .toList();
    }
}
