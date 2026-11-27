package com.nexdrop.domain.parcel.service;

import com.nexdrop.domain.notification.model.NotificationType;
import com.nexdrop.domain.notification.service.NotificationService;
import com.nexdrop.domain.parcel.dto.DirectDeliveryConfirmRequest;
import com.nexdrop.domain.parcel.dto.ParcelHistoryResponse;
import com.nexdrop.domain.parcel.dto.ParcelIntakeRequest;
import com.nexdrop.domain.parcel.dto.ParcelIntakeResponse;
import com.nexdrop.domain.parcel.dto.ParcelPhotoDto;
import com.nexdrop.domain.parcel.dto.ParcelPhotoResponse;
import com.nexdrop.domain.parcel.dto.ParcelResponse;
import com.nexdrop.domain.parcel.dto.PreRegisterParcelRequest;
import com.nexdrop.domain.parcel.dto.RegisterParcelRequest;
import com.nexdrop.domain.parcel.dto.ReturnToStorageRequest;
import com.nexdrop.domain.parcel.exception.DeliveryRestrictionViolationException;
import com.nexdrop.domain.parcel.exception.DuplicateParcelException;
import com.nexdrop.domain.parcel.exception.InvalidParcelStateException;
import com.nexdrop.domain.parcel.exception.ParcelAccessDeniedException;
import com.nexdrop.domain.parcel.exception.ParcelNotFoundException;
import com.nexdrop.domain.parcel.model.DeliveryRestriction;
import com.nexdrop.domain.parcel.model.IntakeType;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelHistory;
import com.nexdrop.domain.parcel.model.ParcelIntake;
import com.nexdrop.domain.parcel.model.ParcelPhoto;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelIntakeRepository;
import com.nexdrop.domain.parcel.repository.ParcelOtpAuthorizationRepository;
import com.nexdrop.domain.parcel.repository.ParcelPhotoRepository;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Service managing parcel custody lifecycle, reception intake, delivery restrictions,
 * and immutable custody history audit trails.
 */
@Service
public class ParcelService {

    private static final Set<ParcelStatus> TERMINAL_STATUSES = Set.of(
            ParcelStatus.COLLECTED_AT_RECEPTION,
            ParcelStatus.DELIVERED_TO_DOORSTEP,
            ParcelStatus.DELIVERED_DIRECT_RESIDENT_CONFIRMED
    );

    private final SocietyRepository societyRepository;
    private final ApartmentUnitRepository unitRepository;
    private final UserRepository userRepository;
    private final ParcelRepository parcelRepository;
    private final ParcelIntakeRepository intakeRepository;
    private final ParcelPhotoRepository photoRepository;
    private final ParcelHistoryRepository historyRepository;
    private final NotificationService notificationService;
    private final ParcelOtpAuthorizationRepository authorizationRepository;

    public ParcelService(
            SocietyRepository societyRepository,
            ApartmentUnitRepository unitRepository,
            UserRepository userRepository,
            ParcelRepository parcelRepository,
            ParcelIntakeRepository intakeRepository,
            ParcelPhotoRepository photoRepository,
            ParcelHistoryRepository historyRepository,
            NotificationService notificationService,
            ParcelOtpAuthorizationRepository authorizationRepository) {
        this.societyRepository = societyRepository;
        this.unitRepository = unitRepository;
        this.userRepository = userRepository;
        this.parcelRepository = parcelRepository;
        this.intakeRepository = intakeRepository;
        this.photoRepository = photoRepository;
        this.historyRepository = historyRepository;
        this.notificationService = notificationService;
        this.authorizationRepository = authorizationRepository;
    }

    /**
     * Reception registers a newly received parcel and records physical intake into storage racks.
     */
    @Transactional
    public ParcelResponse registerReceivedParcel(RegisterParcelRequest request) {
        Society society = findSociety(request.societyId());
        User staff = findUser(request.staffId(), request.societyId());
        validateStaffRole(staff);

        User resident = findUser(request.residentId(), request.societyId());

        if (resident.getRole() == UserRole.RESIDENT && !resident.isUnitVerified()) {
            throw new org.springframework.security.access.AccessDeniedException("Resident unit ownership is pending verification by society management. Parcel intake for this resident is restricted.");
        }
        validateResidentRole(resident);

        ApartmentUnit unit = findUnit(request.unitId(), request.societyId());
        validateResidentUnitAssociation(resident, unit);

        // Fail-Fast: Enforce Delivery Restriction invariant (OPEN_BOX / CUSTOMER_ONLY cannot be intaken by reception)
        if (request.deliveryRestriction() == DeliveryRestriction.OPEN_BOX
                || request.deliveryRestriction() == DeliveryRestriction.CUSTOMER_ONLY) {
            throw new DeliveryRestrictionViolationException(
                    "Reception intake is strictly prohibited for " + request.deliveryRestriction()
                            + " parcels. Direct resident handover is required.");
        }

        // Duplicate Check: Cannot register another active parcel with same courier & tracking number
        checkDuplicateActiveParcel(request.societyId(), request.courierPartner(), request.trackingNumber());

        // 1. Create and persist Parcel entity
        Parcel parcel = new Parcel(society, unit, resident, request.trackingNumber(), request.courierPartner());
        parcel.setVendorName(request.vendorName());
        parcel.setItemDescription(request.itemDescription());
        parcel.setDeliveryRestriction(request.deliveryRestriction());
        parcel.setStatus(ParcelStatus.RECEIVED_AT_RECEPTION);
        parcel.setHoldingLocation(request.holdingLocation());
        parcel.setReceivedAt(LocalDateTime.now());

        Parcel savedParcel = parcelRepository.save(parcel);

        // 2. Create and persist ParcelIntake check-in entity
        ParcelIntake intake = new ParcelIntake(
                society, savedParcel, staff, IntakeType.INITIAL_RECEIPT,
                request.conditionStatus(), request.holdingLocation()
        );
        intake.setStaffNotes(request.staffNotes());
        ParcelIntake savedIntake = intakeRepository.save(intake);

        // 3. Persist photo metadata if present
        List<ParcelPhoto> savedPhotos = savePhotos(society, savedParcel, savedIntake, request.photos());

        // 4. Record immutable custody audit trail
        recordHistory(society, savedParcel, null, ParcelStatus.RECEIVED_AT_RECEPTION,
                staff, "Parcel received at reception desk by staff " + staff.getFullName()
                        + " in condition " + request.conditionStatus() + ", placed in " + request.holdingLocation());

        // 5. Notify resident
        if (savedParcel.getResident() != null) {
            notificationService.createNotification(
                    society, savedParcel.getResident(), savedParcel,
                    NotificationType.PARCEL_ARRIVED,
                    "Parcel Arrived (" + savedParcel.getTrackingNumber() + ")",
                    "Your parcel from " + (savedParcel.getVendorName() != null ? savedParcel.getVendorName() : savedParcel.getCourierPartner())
                            + " has arrived at reception and is stored at " + request.holdingLocation() + "."
            );
        }

        return mapToParcelResponse(savedParcel, savedPhotos, savedIntake);
    }

    /**
     * Resident or staff pre-registers an upcoming expected shipment.
     */
    @Transactional
    public ParcelResponse preRegisterExpectedParcel(PreRegisterParcelRequest request) {
        Society society = findSociety(request.societyId());
        User resident = findUser(request.residentId(), request.societyId());

        if (resident.getRole() == UserRole.RESIDENT && !resident.isUnitVerified()) {
            throw new org.springframework.security.access.AccessDeniedException("Resident unit ownership is pending verification by society management. Parcel intake for this resident is restricted.");
        }

        ApartmentUnit unit;
        if (request.unitId() != null) {
            unit = findUnit(request.unitId(), request.societyId());
            validateResidentUnitAssociation(resident, unit);
        } else {
            if (resident.getUnit() == null) {
                throw new IllegalArgumentException("Resident " + resident.getId() + " is not assigned to an apartment unit");
            }
            unit = resident.getUnit();
        }

        // Duplicate Check
        checkDuplicateActiveParcel(request.societyId(), request.courierPartner(), request.trackingNumber());

        Parcel parcel = new Parcel(society, unit, resident, request.trackingNumber(), request.courierPartner());
        parcel.setVendorName(request.vendorName());
        parcel.setItemDescription(request.itemDescription());
        parcel.setDeliveryRestriction(request.deliveryRestriction());
        parcel.setStatus(ParcelStatus.EXPECTED);
        parcel.setExpectedDate(request.expectedDate());

        Parcel savedParcel = parcelRepository.save(parcel);

        recordHistory(society, savedParcel, null, ParcelStatus.EXPECTED,
                resident, "Expected parcel pre-registered with restriction: " + request.deliveryRestriction());

        return mapToParcelResponse(savedParcel, List.of(), null);
    }

    /**
     * Reception completes physical intake for an already pre-registered EXPECTED parcel.
     */
    @Transactional
    public ParcelResponse recordReceptionIntake(Long parcelId, ParcelIntakeRequest request) {
        Society society = findSociety(request.societyId());
        User staff = findUser(request.staffId(), request.societyId());
        validateStaffRole(staff);

        Parcel parcel = findParcel(parcelId, request.societyId());

        if (parcel.getStatus() != ParcelStatus.EXPECTED) {
            throw new InvalidParcelStateException(
                    "Cannot intake parcel " + parcelId + " because current status is " + parcel.getStatus()
                            + " (expected: EXPECTED)");
        }

        // Fail-Fast: Enforce Delivery Restriction invariant
        if (parcel.getDeliveryRestriction() == DeliveryRestriction.OPEN_BOX
                || parcel.getDeliveryRestriction() == DeliveryRestriction.CUSTOMER_ONLY) {
            throw new DeliveryRestrictionViolationException(
                    "Reception intake is strictly prohibited for " + parcel.getDeliveryRestriction()
                            + " parcels. Direct resident handover is required.");
        }

        ParcelStatus previousStatus = parcel.getStatus();
        parcel.setStatus(ParcelStatus.RECEIVED_AT_RECEPTION);
        parcel.setHoldingLocation(request.holdingLocation());
        parcel.setReceivedAt(LocalDateTime.now());
        Parcel updatedParcel = parcelRepository.save(parcel);

        ParcelIntake intake = new ParcelIntake(
                society, updatedParcel, staff, IntakeType.INITIAL_RECEIPT,
                request.conditionStatus(), request.holdingLocation()
        );
        intake.setStaffNotes(request.staffNotes());
        ParcelIntake savedIntake = intakeRepository.save(intake);

        List<ParcelPhoto> savedPhotos = savePhotos(society, updatedParcel, savedIntake, request.photos());

        recordHistory(society, updatedParcel, previousStatus, ParcelStatus.RECEIVED_AT_RECEPTION,
                staff, "Physical reception intake completed by staff " + staff.getFullName()
                        + " in condition " + request.conditionStatus() + ", placed in " + request.holdingLocation());

        // Notify resident
        if (updatedParcel.getResident() != null) {
            notificationService.createNotification(
                    society, updatedParcel.getResident(), updatedParcel,
                    NotificationType.PARCEL_ARRIVED,
                    "Parcel Checked In (" + updatedParcel.getTrackingNumber() + ")",
                    "Your parcel has arrived at reception and is placed in " + request.holdingLocation() + "."
            );
        }

        return mapToParcelResponse(updatedParcel, savedPhotos, savedIntake);
    }

    /**
     * Resident confirms in-person direct delivery from courier (bypassing reception holding racks).
     */
    @Transactional
    public ParcelResponse confirmDirectDelivery(Long parcelId, DirectDeliveryConfirmRequest request) {
        Society society = findSociety(request.societyId());
        User resident = findUser(request.residentId(), request.societyId());

        if (resident.getRole() == UserRole.RESIDENT && !resident.isUnitVerified()) {
            throw new org.springframework.security.access.AccessDeniedException("Resident unit ownership is pending verification by society management. Parcel intake for this resident is restricted.");
        }

        Parcel parcel = findParcel(parcelId, request.societyId());

        if (!parcel.getResident().getId().equals(resident.getId())) {
            throw new ParcelAccessDeniedException("Resident " + resident.getId() + " does not own parcel " + parcelId);
        }

        if (TERMINAL_STATUSES.contains(parcel.getStatus())) {
            throw new InvalidParcelStateException(
                    "Parcel " + parcelId + " is already in terminal delivery state: " + parcel.getStatus());
        }

        ParcelStatus previousStatus = parcel.getStatus();
        parcel.setStatus(ParcelStatus.DELIVERED_DIRECT_RESIDENT_CONFIRMED);
        parcel.setDeliveredAt(LocalDateTime.now());
        Parcel updatedParcel = parcelRepository.save(parcel);

        String note = request.notes() != null && !request.notes().isBlank()
                ? request.notes()
                : "Resident confirmed direct courier delivery at entrance";
        recordHistory(society, updatedParcel, previousStatus, ParcelStatus.DELIVERED_DIRECT_RESIDENT_CONFIRMED,
                resident, note);

        List<ParcelPhoto> photos = photoRepository.findBySocietyIdAndParcelId(society.getId(), parcelId);
        ParcelIntake latestIntake = findLatestIntake(society.getId(), parcelId);

        return mapToParcelResponse(updatedParcel, photos, latestIntake);
    }

    /**
     * Reception checks an undelivered / failed parcel back into reception storage.
     */
    @Transactional
    public ParcelResponse returnToStorage(Long parcelId, ReturnToStorageRequest request) {
        Society society = findSociety(request.societyId());
        User staff = findUser(request.staffId(), request.societyId());
        validateStaffRole(staff);

        Parcel parcel = findParcel(parcelId, request.societyId());

        if (parcel.getStatus() != ParcelStatus.DELIVERY_FAILED && parcel.getStatus() != ParcelStatus.OUT_FOR_DELIVERY) {
            throw new InvalidParcelStateException(
                    "Cannot return parcel " + parcelId + " to storage from status: " + parcel.getStatus()
                            + " (must be DELIVERY_FAILED or OUT_FOR_DELIVERY)");
        }

        ParcelStatus previousStatus = parcel.getStatus();
        parcel.setStatus(ParcelStatus.RETURNED_TO_STORAGE);
        parcel.setHoldingLocation(request.holdingLocation());
        Parcel updatedParcel = parcelRepository.save(parcel);

        ParcelIntake intake = new ParcelIntake(
                society, updatedParcel, staff, IntakeType.RETURN_TO_STORAGE,
                request.conditionStatus(), request.holdingLocation()
        );
        intake.setStaffNotes(request.staffNotes());
        ParcelIntake savedIntake = intakeRepository.save(intake);

        recordHistory(society, updatedParcel, previousStatus, ParcelStatus.RETURNED_TO_STORAGE,
                staff, "Undelivered parcel returned to reception storage by staff " + staff.getFullName()
                        + " in condition " + request.conditionStatus() + ", rack: " + request.holdingLocation());

        List<ParcelPhoto> photos = photoRepository.findBySocietyIdAndParcelId(society.getId(), parcelId);
        return mapToParcelResponse(updatedParcel, photos, savedIntake);
    }

    /**
     * Views parcel details, strictly enforcing resident and society isolation.
     */
    @Transactional(readOnly = true)
    public ParcelResponse getParcelDetails(Long parcelId, Long societyId, Long requesterId, boolean isStaff) {
        Parcel parcel = findParcel(parcelId, societyId);

        if (!isStaff && requesterId != null && !parcel.getResident().getId().equals(requesterId)) {
            throw new ParcelAccessDeniedException(
                    "Access denied: User " + requesterId + " does not have permission to view parcel " + parcelId);
        }

        List<ParcelPhoto> photos = photoRepository.findBySocietyIdAndParcelId(societyId, parcelId);
        ParcelIntake latestIntake = findLatestIntake(societyId, parcelId);

        return mapToParcelResponse(parcel, photos, latestIntake);
    }

    /**
     * Lists parcels for a resident with optional status filter.
     */
    @Transactional(readOnly = true)
    public List<ParcelResponse> listResidentParcels(Long societyId, Long residentId, ParcelStatus statusFilter) {
        findSociety(societyId);
        User resident = findUser(residentId, societyId);

        if (resident.getRole() == UserRole.RESIDENT && !resident.isUnitVerified()) {
            throw new org.springframework.security.access.AccessDeniedException("Resident unit ownership is pending verification by society management. Parcel access is restricted.");
        }

        List<Parcel> parcels = parcelRepository.findBySocietyIdAndResidentId(societyId, resident.getId());
        if (statusFilter != null) {
            parcels = parcels.stream().filter(p -> p.getStatus() == statusFilter).toList();
        }

        return parcels.stream()
                .sorted(Comparator.comparing(Parcel::getCreatedAt).reversed())
                .map(p -> {
                    List<ParcelPhoto> photos = photoRepository.findBySocietyIdAndParcelId(societyId, p.getId());
                    ParcelIntake latestIntake = findLatestIntake(societyId, p.getId());
                    return mapToParcelResponse(p, photos, latestIntake);
                })
                .toList();
    }

    /**
     * Lists parcels for reception/admin management with flexible filters.
     */
    @Transactional(readOnly = true)
    public List<ParcelResponse> listSocietyParcels(
            Long societyId, Long staffId, ParcelStatus statusFilter, Long unitId, String trackingNumber) {
        findSociety(societyId);
        User staff = findUser(staffId, societyId);
        validateStaffRole(staff);

        List<Parcel> parcels;
        if (unitId != null && statusFilter != null) {
            parcels = parcelRepository.findBySocietyIdAndUnitIdAndStatus(societyId, unitId, statusFilter);
        } else if (unitId != null) {
            parcels = parcelRepository.findBySocietyIdAndUnitId(societyId, unitId);
        } else if (trackingNumber != null && !trackingNumber.isBlank()) {
            parcels = parcelRepository.findBySocietyIdAndTrackingNumber(societyId, trackingNumber.trim());
        } else if (statusFilter != null) {
            parcels = parcelRepository.findBySocietyIdAndStatus(societyId, statusFilter);
        } else {
            parcels = parcelRepository.findBySocietyId(societyId);
        }

        return parcels.stream()
                .sorted(Comparator.comparing(Parcel::getCreatedAt).reversed())
                .map(p -> {
                    List<ParcelPhoto> photos = photoRepository.findBySocietyIdAndParcelId(societyId, p.getId());
                    ParcelIntake latestIntake = findLatestIntake(societyId, p.getId());
                    return mapToParcelResponse(p, photos, latestIntake);
                })
                .toList();
    }

    /**
     * Retrieves the chronological custody audit trail for a parcel.
     */
    @Transactional(readOnly = true)
    public List<ParcelHistoryResponse> getParcelHistory(Long parcelId, Long societyId, Long requesterId, boolean isStaff) {
        Parcel parcel = findParcel(parcelId, societyId);

        if (!isStaff && requesterId != null && !parcel.getResident().getId().equals(requesterId)) {
            throw new ParcelAccessDeniedException(
                    "Access denied: User " + requesterId + " does not have permission to view history for parcel " + parcelId);
        }

        List<ParcelHistory> history = historyRepository.findBySocietyIdAndParcelIdOrderByCreatedAtAsc(societyId, parcelId);

        return history.stream()
                .map(h -> new ParcelHistoryResponse(
                        h.getId(),
                        h.getParcel().getId(),
                        h.getFromStatus(),
                        h.getToStatus(),
                        h.getActor().getId(),
                        h.getActor().getFullName(),
                        h.getActorRole(),
                        h.getActionDescription(),
                        h.getCreatedAt()
                ))
                .toList();
    }

    // --- Private Helper Methods ---

    private Society findSociety(Long societyId) {
        return societyRepository.findById(societyId)
                .orElseThrow(() -> new IllegalArgumentException("Society not found: " + societyId));
    }

    private User findUser(Long userId, Long societyId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        if (!user.getSociety().getId().equals(societyId)) {
            throw new IllegalArgumentException("User " + userId + " does not belong to society: " + societyId);
        }
        return user;
    }

    private ApartmentUnit findUnit(Long unitId, Long societyId) {
        return unitRepository.findByIdAndSocietyId(unitId, societyId)
                .orElseThrow(() -> new IllegalArgumentException("Apartment unit " + unitId + " not found in society " + societyId));
    }

    private Parcel findParcel(Long parcelId, Long societyId) {
        return parcelRepository.findByIdAndSocietyId(parcelId, societyId)
                .orElseThrow(() -> new ParcelNotFoundException("Parcel not found with id: " + parcelId + " in society: " + societyId));
    }

    private void validateStaffRole(User staff) {
        if (staff.getRole() != UserRole.RECEPTION && staff.getRole() != UserRole.ADMIN) {
            throw new IllegalArgumentException("Staff operation requires RECEPTION or ADMIN role, but user has: " + staff.getRole());
        }
    }

    private void validateResidentRole(User resident) {
        if (resident.getRole() != UserRole.RESIDENT) {
            throw new IllegalArgumentException("Recipient must have role RESIDENT, but user has: " + resident.getRole());
        }
    }

    private void validateResidentUnitAssociation(User resident, ApartmentUnit unit) {
        if (resident.getUnit() != null && !resident.getUnit().getId().equals(unit.getId())) {
            throw new IllegalArgumentException(
                    "Resident " + resident.getId() + " belongs to unit " + resident.getUnit().getId()
                            + ", not the specified unit " + unit.getId());
        }
    }

    private void checkDuplicateActiveParcel(Long societyId, String courierPartner, String trackingNumber) {
        List<Parcel> existing = parcelRepository.findBySocietyIdAndCourierPartnerAndTrackingNumber(
                societyId, courierPartner, trackingNumber);
        boolean hasActive = existing.stream().anyMatch(p -> !TERMINAL_STATUSES.contains(p.getStatus()));
        if (hasActive) {
            throw new DuplicateParcelException(
                    "Active parcel already exists for tracking number " + trackingNumber
                            + " with courier partner " + courierPartner);
        }
    }

    private List<ParcelPhoto> savePhotos(Society society, Parcel parcel, ParcelIntake intake, List<ParcelPhotoDto> dtos) {
        if (dtos == null || dtos.isEmpty()) {
            return List.of();
        }
        return dtos.stream()
                .map(dto -> {
                    ParcelPhoto photo = new ParcelPhoto(
                            society, parcel, intake, dto.photoType(),
                            dto.storagePath(), dto.originalFilename(),
                            dto.fileSizeBytes(), dto.contentType(), dto.checksumSha256()
                    );
                    return photoRepository.save(photo);
                })
                .toList();
    }

    private void recordHistory(
            Society society, Parcel parcel, ParcelStatus fromStatus, ParcelStatus toStatus,
            User actor, String description) {
        ParcelHistory history = new ParcelHistory(
                society, parcel, fromStatus, toStatus, actor, actor.getRole(), description
        );
        historyRepository.save(history);
    }

    private ParcelIntake findLatestIntake(Long societyId, Long parcelId) {
        List<ParcelIntake> intakes = intakeRepository.findBySocietyIdAndParcelId(societyId, parcelId);
        if (intakes.isEmpty()) {
            return null;
        }
        return intakes.stream()
                .max(Comparator.comparing(ParcelIntake::getIntakeTimestamp))
                .orElse(null);
    }

    private ParcelResponse mapToParcelResponse(Parcel parcel, List<ParcelPhoto> photos, ParcelIntake latestIntake) {
        List<ParcelPhotoResponse> photoResponses = photos != null
                ? photos.stream()
                .map(p -> new ParcelPhotoResponse(
                        p.getId(), p.getPhotoType(), p.getStoragePath(),
                        p.getOriginalFilename(), p.getFileSizeBytes(),
                        p.getContentType(), p.getChecksumSha256(), p.getCreatedAt()))
                .toList()
                : List.of();

        ParcelIntakeResponse intakeResponse = latestIntake != null
                ? new ParcelIntakeResponse(
                latestIntake.getId(), latestIntake.getIntakeType(),
                latestIntake.getConditionStatus(), latestIntake.getHoldingRack(),
                latestIntake.getStaff().getId(), latestIntake.getStaff().getFullName(),
                latestIntake.getStaffNotes(), latestIntake.getIntakeTimestamp())
                : null;

        String authStatus = "NONE";
        Long activeAuthId = null;
        String activeStaffName = null;
        LocalDateTime authExpiresAt = null;

        if (Boolean.TRUE.equals(parcel.getIsOtpRequired()) && authorizationRepository != null) {
            var latestOpt = authorizationRepository
                    .findFirstBySocietyIdAndParcelIdOrderByRequestedAtDesc(
                            parcel.getSociety().getId(), parcel.getId());
            if (latestOpt.isPresent()) {
                var auth = latestOpt.get();
                authStatus = auth.getStatus().name();
                activeAuthId = auth.getId();
                if (auth.getRequestingStaff() != null) {
                    activeStaffName = auth.getRequestingStaff().getFullName();
                }
                authExpiresAt = auth.getExpiresAt();
            } else if (!Boolean.TRUE.equals(parcel.getInitialRevealConsumed())) {
                authStatus = "INITIAL_AVAILABLE";
            } else {
                authStatus = "INITIAL_CONSUMED";
            }
        }

        String initialStaffName = parcel.getInitialRevealedByStaff() != null 
                ? parcel.getInitialRevealedByStaff().getFullName() 
                : null;

        return new ParcelResponse(
                parcel.getId(),
                parcel.getSociety().getId(),
                parcel.getUnit().getId(),
                parcel.getUnit().getUnitNumber(),
                parcel.getResident().getId(),
                parcel.getResident().getFullName(),
                parcel.getTrackingNumber(),
                parcel.getCourierPartner(),
                parcel.getVendorName(),
                parcel.getItemDescription(),
                parcel.getDeliveryRestriction(),
                parcel.getStatus(),
                parcel.getHoldingLocation(),
                parcel.getExpectedDate(),
                parcel.getReceivedAt(),
                parcel.getDeliveredAt(),
                parcel.getCreatedAt(),
                parcel.getUpdatedAt(),
                photoResponses,
                intakeResponse,
                parcel.getIsOtpRequired(),
                parcel.getDeliveryInstructions(),
                authStatus,
                activeAuthId,
                activeStaffName,
                authExpiresAt,
                parcel.getInitialRevealConsumed(),
                parcel.getInitialRevealedAt(),
                initialStaffName
        );
    }
}

