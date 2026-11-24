package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.dto.*;
import com.nexdrop.domain.delivery.exception.*;
import com.nexdrop.domain.delivery.model.*;
import com.nexdrop.domain.delivery.repository.*;
import com.nexdrop.domain.notification.model.NotificationType;
import com.nexdrop.domain.notification.service.NotificationService;
import com.nexdrop.domain.parcel.dto.ParcelResponse;
import com.nexdrop.domain.parcel.exception.ParcelAccessDeniedException;
import com.nexdrop.domain.parcel.model.DeliveryRestriction;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelHistory;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Service coordinating end-to-end Delivery and Booking workflows, connecting client DTOs
 * to transactional domain services (BookingOrchestratorService, BookingCancellationService,
 * RunnerAssignmentService, DeliveryAttemptService, HandoverOtpService, HandoverOtpVerificationService).
 */
@Service
public class DeliveryService {

    private final SocietyRepository societyRepository;
    private final UserRepository userRepository;
    private final DeliverySlotRepository deliverySlotRepository;
    private final DeliveryBookingRepository deliveryBookingRepository;
    private final BookingParcelRepository bookingParcelRepository;
    private final DeliveryAssignmentRepository deliveryAssignmentRepository;
    private final DeliveryAttemptRepository deliveryAttemptRepository;
    private final HandoverOtpRepository handoverOtpRepository;
    private final ParcelRepository parcelRepository;
    private final ParcelHistoryRepository parcelHistoryRepository;
    private final NotificationService notificationService;

    private final BookingOrchestratorService bookingOrchestratorService;
    private final BookingCancellationService bookingCancellationService;
    private final RunnerAssignmentService runnerAssignmentService;
    private final DeliveryAttemptService deliveryAttemptService;
    private final HandoverOtpService handoverOtpService;
    private final HandoverOtpVerificationService handoverOtpVerificationService;

    public DeliveryService(
            SocietyRepository societyRepository,
            UserRepository userRepository,
            DeliverySlotRepository deliverySlotRepository,
            DeliveryBookingRepository deliveryBookingRepository,
            BookingParcelRepository bookingParcelRepository,
            DeliveryAssignmentRepository deliveryAssignmentRepository,
            DeliveryAttemptRepository deliveryAttemptRepository,
            HandoverOtpRepository handoverOtpRepository,
            ParcelRepository parcelRepository,
            ParcelHistoryRepository parcelHistoryRepository,
            @Autowired(required = false) NotificationService notificationService,
            BookingOrchestratorService bookingOrchestratorService,
            BookingCancellationService bookingCancellationService,
            RunnerAssignmentService runnerAssignmentService,
            DeliveryAttemptService deliveryAttemptService,
            HandoverOtpService handoverOtpService,
            HandoverOtpVerificationService handoverOtpVerificationService) {
        this.societyRepository = societyRepository;
        this.userRepository = userRepository;
        this.deliverySlotRepository = deliverySlotRepository;
        this.deliveryBookingRepository = deliveryBookingRepository;
        this.bookingParcelRepository = bookingParcelRepository;
        this.deliveryAssignmentRepository = deliveryAssignmentRepository;
        this.deliveryAttemptRepository = deliveryAttemptRepository;
        this.handoverOtpRepository = handoverOtpRepository;
        this.parcelRepository = parcelRepository;
        this.parcelHistoryRepository = parcelHistoryRepository;
        this.notificationService = notificationService;
        this.bookingOrchestratorService = bookingOrchestratorService;
        this.bookingCancellationService = bookingCancellationService;
        this.runnerAssignmentService = runnerAssignmentService;
        this.deliveryAttemptService = deliveryAttemptService;
        this.handoverOtpService = handoverOtpService;
        this.handoverOtpVerificationService = handoverOtpVerificationService;
    }

    // =========================================================================
    // 1. Resident Delivery Slots & Eligible Parcels
    // =========================================================================

    @Transactional(readOnly = true)
    public List<DeliverySlotResponse> listAvailableSlots(Long societyId, LocalDate date) {
        findSociety(societyId);
        LocalDate queryDate = date != null ? date : LocalDate.now();
        List<DeliverySlot> slots = deliverySlotRepository
                .findBySocietyIdAndSlotDateAndIsActiveTrueOrderByStartTimeAsc(societyId, queryDate);

        return slots.stream()
                .map(DeliverySlotResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ParcelResponse> listEligibleParcels(Long societyId, Long residentId) {
        findSociety(societyId);
        User resident = findUser(residentId, societyId);

        List<Parcel> parcels = parcelRepository.findBySocietyIdAndResidentId(societyId, resident.getId());

        return parcels.stream()
                .filter(p -> p.getStatus() == ParcelStatus.RECEIVED_AT_RECEPTION
                        || p.getStatus() == ParcelStatus.RETURNED_TO_STORAGE)
                .filter(p -> p.getDeliveryRestriction() == DeliveryRestriction.STANDARD)
                .filter(p -> bookingParcelRepository.findByActiveParcelId(p.getId()).isEmpty())
                .sorted(Comparator.comparing(Parcel::getCreatedAt).reversed())
                .map(this::mapToParcelResponse)
                .toList();
    }

    // =========================================================================
    // 2. Booking Lifecycle Operations
    // =========================================================================

    public DeliveryBookingResponse createBooking(CreateBookingRequest request, String idempotencyKeyHeader) {
        findSociety(request.societyId());
        findUser(request.residentId(), request.societyId());

        // Resolve idempotency key
        String rawIdempotencyKey = idempotencyKeyHeader;
        if (rawIdempotencyKey == null || rawIdempotencyKey.isBlank()) {
            rawIdempotencyKey = request.idempotencyKey();
        }
        if (rawIdempotencyKey == null || rawIdempotencyKey.isBlank()) {
            rawIdempotencyKey = UUID.randomUUID().toString();
        }

        String idempotencyKeyHash = sha256Hex(rawIdempotencyKey.trim());

        // Compute canonical payload hash
        List<Long> sortedParcelIds = request.parcelIds() != null
                ? request.parcelIds().stream().sorted().toList()
                : List.of();
        BookingType effectiveBookingType = request.bookingType() != null
                ? request.bookingType()
                : BookingType.DOORSTEP_DELIVERY;

        String canonicalPayload = request.societyId() + ":"
                + request.residentId() + ":"
                + request.unitId() + ":"
                + effectiveBookingType.name() + ":"
                + (request.slotId() != null ? request.slotId() : "null") + ":"
                + sortedParcelIds + ":"
                + (request.deliveryNotes() != null ? request.deliveryNotes().trim() : "");

        String requestPayloadHash = sha256Hex(canonicalPayload);

        BookingCreationCommand cmd = new BookingCreationCommand(
                request.societyId(),
                request.residentId(),
                request.unitId(),
                effectiveBookingType,
                request.slotId(),
                request.parcelIds(),
                idempotencyKeyHash,
                requestPayloadHash,
                request.deliveryNotes()
        );

        DeliveryBooking booking = bookingOrchestratorService.bookDelivery(cmd);

        // Generate initial Handover OTP for doorstep deliveries if none currently exists
        String initialOtp = null;
        if (booking.getBookingType() == BookingType.DOORSTEP_DELIVERY) {
            Optional<HandoverOtp> existingOtp = handoverOtpRepository
                    .findBySocietyIdAndActiveBookingId(request.societyId(), booking.getId());
            if (existingOtp.isEmpty()) {
                HandoverOtpGenerationResult otpResult = handoverOtpService.generateInitialOtp(
                        new GenerateHandoverOtpCommand(request.societyId(), booking.getId(), request.residentId(), null));
                initialOtp = otpResult.rawOtp();
            }
        }

        List<BookingParcelDto> bundledParcelDtos = loadBundledParcelDtos(booking.getSociety().getId(), booking.getId());
        DeliveryBooking reloaded = deliveryBookingRepository.findByIdAndSocietyIdWithDetails(booking.getId(), request.societyId())
                .orElse(booking);
        return DeliveryBookingResponse.fromEntity(reloaded, bundledParcelDtos, initialOtp);
    }

    @Transactional(readOnly = true)
    public DeliveryBookingResponse getBookingDetails(Long bookingId, Long societyId, Long userId, boolean isStaff) {
        DeliveryBooking booking = deliveryBookingRepository.findByIdAndSocietyIdWithDetails(bookingId, societyId)
                .orElseThrow(() -> new DeliveryBookingNotFoundException("Booking not found: " + bookingId));

        if (!isStaff && userId != null && !booking.getResident().getId().equals(userId)) {
            throw new ParcelAccessDeniedException(
                    "User " + userId + " does not have permission to view booking " + bookingId);
        }

        List<BookingParcelDto> parcels = loadBundledParcelDtos(societyId, bookingId);
        return DeliveryBookingResponse.fromEntity(booking, parcels);
    }

    @Transactional(readOnly = true)
    public List<DeliveryBookingResponse> listResidentBookings(Long societyId, Long residentId) {
        findSociety(societyId);
        User resident = findUser(residentId, societyId);

        if (resident.getUnit() == null) {
            return List.of();
        }

        List<DeliveryBooking> bookings = deliveryBookingRepository
                .findBySocietyIdAndUnitIdOrderByCreatedAtDesc(societyId, resident.getUnit().getId());

        return bookings.stream()
                .filter(b -> b.getResident().getId().equals(residentId))
                .map(b -> DeliveryBookingResponse.fromEntity(b, loadBundledParcelDtos(societyId, b.getId())))
                .toList();
    }

    @Transactional
    public DeliveryBookingResponse cancelBooking(Long bookingId, Long societyId, Long residentId) {
        DeliveryBooking booking = findBooking(bookingId, societyId);

        if (residentId != null && !booking.getResident().getId().equals(residentId)) {
            throw new ParcelAccessDeniedException(
                    "Resident " + residentId + " does not own booking " + bookingId);
        }

        DeliveryBooking cancelledBooking = bookingCancellationService.cancelBooking(societyId, bookingId);
        DeliveryBooking reloaded = deliveryBookingRepository.findByIdAndSocietyIdWithDetails(bookingId, societyId)
                .orElse(cancelledBooking);
        List<BookingParcelDto> parcels = loadBundledParcelDtos(societyId, bookingId);
        return DeliveryBookingResponse.fromEntity(reloaded, parcels);
    }

    // =========================================================================
    // 3. Handover OTP Management
    // =========================================================================

    @Transactional(readOnly = true)
    public HandoverOtpResponse getHandoverOtp(Long bookingId, Long societyId, Long residentId) {
        DeliveryBooking booking = findBooking(bookingId, societyId);

        if (residentId != null && !booking.getResident().getId().equals(residentId)) {
            throw new ParcelAccessDeniedException(
                    "Resident " + residentId + " does not have access to OTP for booking " + bookingId);
        }

        HandoverOtp activeOtp = handoverOtpRepository.findBySocietyIdAndActiveBookingId(societyId, bookingId)
                .or(() -> handoverOtpRepository.findTopBySocietyIdAndBookingIdOrderByCreatedAtDesc(societyId, bookingId))
                .orElseThrow(() -> new ResourceNotFoundException("No handover OTP found for booking " + bookingId));

        return HandoverOtpResponse.fromEntity(activeOtp);
    }

    public HandoverOtpResponse regenerateHandoverOtp(Long bookingId, RegenerateOtpRequest request) {
        RegenerateHandoverOtpCommand command = new RegenerateHandoverOtpCommand(
                request.societyId(),
                bookingId,
                request.requestedByUserId(),
                request.expiresAt()
        );

        HandoverOtpGenerationResult result = handoverOtpService.regenerateOtp(command);
        return HandoverOtpResponse.fromGenerationResult(result);
    }

    // =========================================================================
    // 4. Runner Assignment (Staff / Reception / Admin)
    // =========================================================================

    @Transactional(readOnly = true)
    public List<DeliveryBookingResponse> listUnassignedBookings(Long societyId, Long staffId) {
        findSociety(societyId);
        User staff = findUser(staffId, societyId);
        validateStaffRole(staff);

        List<DeliveryBooking> confirmedBookings = deliveryBookingRepository
                .findBySocietyIdAndStatus(societyId, BookingStatus.CONFIRMED);

        return confirmedBookings.stream()
                .filter(b -> b.getBookingType() == BookingType.DOORSTEP_DELIVERY)
                .filter(b -> deliveryAssignmentRepository.findBySocietyIdAndBookingIdAndStatusIn(
                        societyId, b.getId(), List.of(AssignmentStatus.ASSIGNED, AssignmentStatus.ACCEPTED)).isEmpty())
                .sorted(Comparator.comparing(DeliveryBooking::getCreatedAt).reversed())
                .map(b -> DeliveryBookingResponse.fromEntity(b, loadBundledParcelDtos(societyId, b.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RunnerDetailsResponse> listEligibleRunners(Long societyId, Long staffId) {
        findSociety(societyId);
        User staff = findUser(staffId, societyId);
        validateStaffRole(staff);

        List<User> runners = userRepository.findBySocietyIdAndRole(societyId, UserRole.RUNNER);

        return runners.stream()
                .filter(User::isActive)
                .map(RunnerDetailsResponse::fromEntity)
                .toList();
    }

    public DeliveryAssignmentResponse assignRunner(AssignRunnerRequest request) {
        RunnerAssignmentCommand cmd = new RunnerAssignmentCommand(
                request.societyId(),
                request.bookingId(),
                request.runnerId(),
                request.assignedByUserId()
        );

        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(cmd);
        return DeliveryAssignmentResponse.fromEntity(assignment);
    }

    @Transactional(readOnly = true)
    public DeliveryAssignmentResponse getAssignmentDetails(Long assignmentId, Long societyId) {
        DeliveryAssignment assignment = deliveryAssignmentRepository.findByIdAndSocietyId(assignmentId, societyId)
                .orElseThrow(() -> new DeliveryAssignmentNotFoundException("Assignment not found: " + assignmentId));
        return DeliveryAssignmentResponse.fromEntity(assignment);
    }

    // =========================================================================
    // 5. Runner Delivery Execution & Verification
    // =========================================================================

    @Transactional(readOnly = true)
    public List<DeliveryAssignmentResponse> listRunnerAssignments(Long societyId, Long runnerId) {
        findSociety(societyId);
        User runner = findUser(runnerId, societyId);
        if (runner.getRole() != UserRole.RUNNER) {
            throw new IllegalArgumentException("User " + runnerId + " is not a runner");
        }

        List<DeliveryAssignment> assigned = deliveryAssignmentRepository
                .findBySocietyIdAndRunnerIdAndStatus(societyId, runnerId, AssignmentStatus.ASSIGNED);
        List<DeliveryAssignment> accepted = deliveryAssignmentRepository
                .findBySocietyIdAndRunnerIdAndStatus(societyId, runnerId, AssignmentStatus.ACCEPTED);

        List<DeliveryAssignment> combined = new ArrayList<>();
        combined.addAll(assigned);
        combined.addAll(accepted);
        combined.sort(Comparator.comparing(DeliveryAssignment::getAssignedAt).reversed());

        return combined.stream()
                .map(DeliveryAssignmentResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DeliveryAssignmentResponse> listRunnerHistory(Long societyId, Long runnerId) {
        findSociety(societyId);
        User runner = findUser(runnerId, societyId);
        if (runner.getRole() != UserRole.RUNNER) {
            throw new IllegalArgumentException("User " + runnerId + " is not a runner");
        }

        List<DeliveryAssignment> all = deliveryAssignmentRepository
                .findBySocietyIdAndRunnerIdOrderByAssignedAtDesc(societyId, runnerId);

        return all.stream()
                .filter(a -> a.getStatus() == AssignmentStatus.COMPLETED
                        || a.getStatus() == AssignmentStatus.REASSIGNED)
                .map(DeliveryAssignmentResponse::fromEntity)
                .toList();
    }

    @Transactional
    public DeliveryAssignmentResponse confirmRunnerPickup(Long assignmentId, Long societyId, Long runnerId) {
        findSociety(societyId);
        User runner = findUser(runnerId, societyId);
        if (runner.getRole() != UserRole.RUNNER) {
            throw new IllegalArgumentException("User " + runnerId + " is not a runner");
        }

        DeliveryAssignment assignment = deliveryAssignmentRepository.findByIdAndSocietyId(assignmentId, societyId)
                .orElseThrow(() -> new DeliveryAssignmentNotFoundException("Assignment not found: " + assignmentId));

        if (!assignment.getRunner().getId().equals(runnerId)) {
            throw new ParcelAccessDeniedException("Runner " + runnerId + " is not assigned to assignment " + assignmentId);
        }

        if (assignment.getStatus() != AssignmentStatus.ASSIGNED) {
            if (assignment.getStatus() == AssignmentStatus.ACCEPTED) {
                return DeliveryAssignmentResponse.fromEntity(assignment);
            }
            throw new IllegalStateException("Assignment " + assignmentId + " cannot be picked up from status: " + assignment.getStatus());
        }

        assignment.setStatus(AssignmentStatus.ACCEPTED);
        DeliveryBooking booking = assignment.getBooking();
        if (booking.getDispatchedAt() == null) {
            booking.setDispatchedAt(LocalDateTime.now());
        }
        if (booking.getStatus() != BookingStatus.DISPATCHED) {
            booking.setStatus(BookingStatus.DISPATCHED);
        }

        List<BookingParcel> bookingParcels = bookingParcelRepository.findBySocietyIdAndBookingIdWithParcel(societyId, booking.getId());
        for (BookingParcel bp : bookingParcels) {
            Parcel parcel = bp.getParcel();
            if (parcel.getStatus() != ParcelStatus.OUT_FOR_DELIVERY) {
                ParcelStatus fromStatus = parcel.getStatus();
                parcel.setStatus(ParcelStatus.OUT_FOR_DELIVERY);
                parcelRepository.save(parcel);

                ParcelHistory history = new ParcelHistory(
                        assignment.getSociety(),
                        parcel,
                        fromStatus,
                        ParcelStatus.OUT_FOR_DELIVERY,
                        runner,
                        runner.getRole(),
                        "Runner " + runner.getFullName() + " confirmed physical pickup; out for delivery"
                );
                parcelHistoryRepository.save(history);

                if (notificationService != null && parcel.getResident() != null) {
                    try {
                        notificationService.createNotification(
                                assignment.getSociety(),
                                parcel.getResident(),
                                parcel,
                                NotificationType.DELIVERY_DISPATCHED,
                                "Parcel Out for Delivery",
                                "Runner " + runner.getFullName() + " has picked up parcel " + parcel.getTrackingNumber() + " for delivery."
                        );
                    } catch (Exception ex) {
                        // Non-critical delivery dispatch notification failure logged
                    }
                }
            }
        }

        deliveryAssignmentRepository.save(assignment);
        deliveryBookingRepository.save(booking);

        return DeliveryAssignmentResponse.fromEntity(assignment);
    }

    @Transactional(readOnly = true)
    public DeliveryBookingResponse getRunnerDeliveryDetails(Long assignmentId, Long societyId, Long runnerId) {
        DeliveryAssignment assignment = deliveryAssignmentRepository.findByIdAndSocietyId(assignmentId, societyId)
                .orElseThrow(() -> new DeliveryAssignmentNotFoundException("Assignment not found: " + assignmentId));

        if (!assignment.getRunner().getId().equals(runnerId)) {
            throw new ParcelAccessDeniedException("Runner " + runnerId + " is not assigned to assignment " + assignmentId);
        }

        DeliveryBooking booking = assignment.getBooking();
        List<BookingParcelDto> parcels = loadBundledParcelDtos(societyId, booking.getId());
        return DeliveryBookingResponse.fromEntity(booking, parcels);
    }

    public DeliveryAttemptResponse recordDeliveryFailure(RecordDeliveryFailureRequest request) {
        if (request.attemptStatus() != AttemptStatus.RESIDENT_UNAVAILABLE
                && request.attemptStatus() != AttemptStatus.RESIDENT_REFUSED) {
            throw new InvalidDeliveryAttemptException(
                    "Failure recording only supports RESIDENT_UNAVAILABLE or RESIDENT_REFUSED status. Provided: "
                            + request.attemptStatus());
        }

        DeliveryAttemptRecordCommand cmd = new DeliveryAttemptRecordCommand(
                request.societyId(),
                request.assignmentId(),
                request.bookingId(),
                request.runnerId(),
                request.attemptStatus(),
                request.runnerNotes(),
                request.parcelOutcomes()
        );

        DeliveryAttempt attempt = deliveryAttemptService.recordDeliveryAttempt(cmd);
        return DeliveryAttemptResponse.fromEntity(attempt);
    }

    @Transactional(readOnly = true)
    public void validateAssignmentAndBooking(Long assignmentId, Long bookingId, Long runnerId, Long societyId) {
        DeliveryAssignment assignment = deliveryAssignmentRepository.findByIdAndSocietyId(assignmentId, societyId)
                .orElseThrow(() -> new InvalidDeliveryAttemptException("Assignment not found: " + assignmentId));

        if (!assignment.isActive()) {
            throw new InvalidDeliveryAttemptException("Cannot verify OTP against inactive assignment: " + assignment.getStatus());
        }
        if (!assignment.getRunner().getId().equals(runnerId)) {
            throw new InvalidDeliveryAttemptException("Runner " + runnerId
                    + " does not match assigned runner " + assignment.getRunner().getId() + " (C8 violation)");
        }
        if (!assignment.getBooking().getId().equals(bookingId)) {
            throw new InvalidDeliveryAttemptException("Booking " + bookingId
                    + " does not match assignment booking " + assignment.getBooking().getId() + " (C8 violation)");
        }
    }

    public HandoverVerificationResult verifyOtpAndCompleteDelivery(VerifyOtpAndDeliverRequest request) {
        VerifyHandoverOtpCommand cmd = new VerifyHandoverOtpCommand(
                request.societyId(),
                request.assignmentId(),
                request.bookingId(),
                request.runnerId(),
                request.rawOtp(),
                request.runnerNotes(),
                request.parcelOutcomes()
        );

        return handoverOtpVerificationService.verifyAndCompleteDoorstepDelivery(cmd);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private Society findSociety(Long societyId) {
        return societyRepository.findById(societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));
    }

    private User findUser(Long userId, Long societyId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (!user.getSociety().getId().equals(societyId)) {
            throw new IllegalArgumentException("User " + userId + " does not belong to society " + societyId);
        }
        return user;
    }

    private DeliveryBooking findBooking(Long bookingId, Long societyId) {
        return deliveryBookingRepository.findByIdAndSocietyId(bookingId, societyId)
                .orElseThrow(() -> new DeliveryBookingNotFoundException("Booking not found: " + bookingId));
    }

    private void validateStaffRole(User staff) {
        if (staff.getRole() != UserRole.RECEPTION && staff.getRole() != UserRole.ADMIN) {
            throw new ParcelAccessDeniedException("Staff role (RECEPTION or ADMIN) required for operation");
        }
    }

    private List<BookingParcelDto> loadBundledParcelDtos(Long societyId, Long bookingId) {
        List<BookingParcel> bps = bookingParcelRepository.findBySocietyIdAndBookingIdWithParcel(societyId, bookingId);
        return bps.stream().map(BookingParcelDto::fromEntity).toList();
    }

    private ParcelResponse mapToParcelResponse(Parcel p) {
        return new ParcelResponse(
                p.getId(),
                p.getSociety().getId(),
                p.getUnit().getId(),
                p.getUnit().getUnitNumber(),
                p.getResident().getId(),
                p.getResident().getFullName(),
                p.getTrackingNumber(),
                p.getCourierPartner(),
                p.getVendorName(),
                p.getItemDescription(),
                p.getDeliveryRestriction(),
                p.getStatus(),
                p.getHoldingLocation(),
                p.getExpectedDate(),
                p.getReceivedAt(),
                p.getDeliveredAt(),
                p.getCreatedAt(),
                p.getUpdatedAt(),
                List.of(),
                null
        );
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }
}
