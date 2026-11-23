package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.dto.DeliveryAttemptRecordCommand;
import com.nexdrop.domain.delivery.dto.ParcelOutcomeItem;
import com.nexdrop.domain.delivery.exception.InvalidDeliveryAttemptException;
import com.nexdrop.domain.delivery.model.AttemptStatus;
import com.nexdrop.domain.delivery.model.BookingParcel;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.DeliveryAssignment;
import com.nexdrop.domain.delivery.model.DeliveryAttempt;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.model.ItemDeliveryStatus;
import com.nexdrop.domain.delivery.repository.BookingParcelRepository;
import com.nexdrop.domain.delivery.repository.DeliveryAssignmentRepository;
import com.nexdrop.domain.delivery.repository.DeliveryAttemptRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelHistory;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Service managing doorstep delivery visit attempt recording, multi-parcel outcome resolution,
 * and parcel custody state updates. Enforces C8 runner consistency invariant.
 */
@Service
public class DeliveryAttemptService {

    private final SocietyRepository societyRepository;
    private final UserRepository userRepository;
    private final DeliveryAssignmentRepository deliveryAssignmentRepository;
    private final DeliveryAttemptRepository deliveryAttemptRepository;
    private final DeliveryBookingRepository deliveryBookingRepository;
    private final BookingParcelRepository bookingParcelRepository;
    private final ParcelRepository parcelRepository;
    private final ParcelHistoryRepository parcelHistoryRepository;

    public DeliveryAttemptService(
            SocietyRepository societyRepository,
            UserRepository userRepository,
            DeliveryAssignmentRepository deliveryAssignmentRepository,
            DeliveryAttemptRepository deliveryAttemptRepository,
            DeliveryBookingRepository deliveryBookingRepository,
            BookingParcelRepository bookingParcelRepository,
            ParcelRepository parcelRepository,
            ParcelHistoryRepository parcelHistoryRepository) {
        this.societyRepository = societyRepository;
        this.userRepository = userRepository;
        this.deliveryAssignmentRepository = deliveryAssignmentRepository;
        this.deliveryAttemptRepository = deliveryAttemptRepository;
        this.deliveryBookingRepository = deliveryBookingRepository;
        this.bookingParcelRepository = bookingParcelRepository;
        this.parcelRepository = parcelRepository;
        this.parcelHistoryRepository = parcelHistoryRepository;
    }

    /**
     * Records a physical doorstep visit attempt and processes parcel-level outcomes atomically.
     * Enforces Invariant C8 (attempt runner, booking, and society must match the assignment).
     *
     * @param command the delivery attempt record command
     * @return the persisted DeliveryAttempt audit entity
     */
    @Transactional
    public DeliveryAttempt recordDeliveryAttempt(DeliveryAttemptRecordCommand command) {
        // 1. Validate tenant society
        Society society = societyRepository.findById(command.societyId())
                .orElseThrow(() -> new InvalidDeliveryAttemptException("Society not found: " + command.societyId()));

        // 2. Load and validate assignment
        DeliveryAssignment assignment = deliveryAssignmentRepository.findByIdAndSocietyId(command.assignmentId(), command.societyId())
                .orElseThrow(() -> new InvalidDeliveryAttemptException("Assignment not found: " + command.assignmentId()));

        if (!assignment.isActive()) {
            throw new InvalidDeliveryAttemptException("Cannot record attempt against inactive assignment: " + assignment.getStatus());
        }

        // 3. Enforce C8 Invariant (Delivery Attempt Runner Consistency)
        if (!assignment.getBooking().getId().equals(command.bookingId())) {
            throw new InvalidDeliveryAttemptException("Attempt bookingId " + command.bookingId()
                    + " does not match assignment bookingId " + assignment.getBooking().getId() + " (C8 violation)");
        }
        if (!assignment.getRunner().getId().equals(command.runnerId())) {
            throw new InvalidDeliveryAttemptException("Attempt runnerId " + command.runnerId()
                    + " does not match assigned runnerId " + assignment.getRunner().getId() + " (C8 violation)");
        }

        // 4. Acquire pessimistic write lock on booking for concurrency protection
        DeliveryBooking booking = deliveryBookingRepository.findByIdAndSocietyIdWithLock(command.bookingId(), command.societyId())
                .orElseThrow(() -> new InvalidDeliveryAttemptException("Booking not found: " + command.bookingId()));

        User runner = assignment.getRunner();

        if (booking.getStatus() == BookingStatus.COMPLETED || booking.getStatus() == BookingStatus.CANCELLED
                || booking.getStatus() == BookingStatus.FAILED) {
            throw new InvalidDeliveryAttemptException("Cannot record attempt on booking in terminal status: " + booking.getStatus());
        }

        // 5. Anti-Bypass Security Boundary: Handover completion requires verified Handover OTP credentials (Milestone 4.7)
        if (command.attemptStatus() == AttemptStatus.SUCCESSFUL_HANDOVER
                || command.attemptStatus() == AttemptStatus.PARTIAL_HANDOVER
                || command.attemptStatus() == AttemptStatus.INCORRECT_OTP_LIMIT) {
            throw new InvalidDeliveryAttemptException("Cannot record " + command.attemptStatus()
                    + " without verified Handover OTP credentials. Handover OTP verification must be performed via HandoverOtpVerificationService (Milestone 4.7). Direct caller invocation is blocked to prevent OTP bypass.");
        }

        // 6. Validate bundled parcels and outcome items
        List<BookingParcel> bundledParcels = bookingParcelRepository.findBySocietyIdAndBookingId(society.getId(), booking.getId());
        validateParcelOutcomes(booking, bundledParcels, command);

        // 7. Calculate sequential attempt number under pessimistic lock
        int count = deliveryAttemptRepository.countBySocietyIdAndBookingId(society.getId(), booking.getId());
        int attemptNumber = count + 1;

        // 8. Persist DeliveryAttempt audit record
        DeliveryAttempt attempt = new DeliveryAttempt(
                society,
                booking,
                assignment,
                runner,
                attemptNumber,
                command.attemptStatus(),
                command.runnerNotes()
        );
        DeliveryAttempt savedAttempt = deliveryAttemptRepository.save(attempt);

        // 9. Process parcel-level outcomes and physical custody state transitions
        Map<Long, ParcelOutcomeItem> outcomeMap = command.parcelOutcomes().stream()
                .collect(Collectors.toMap(ParcelOutcomeItem::parcelId, item -> item, (a, b) -> a));

        LocalDateTime now = LocalDateTime.now();

        for (BookingParcel bp : bundledParcels) {
            Parcel parcel = bp.getParcel();
            ParcelOutcomeItem outcome = outcomeMap.get(parcel.getId());
            ParcelStatus oldStatus = parcel.getStatus();

            // RESIDENT_UNAVAILABLE, RESIDENT_REFUSED
            ItemDeliveryStatus itemStatus = (outcome != null && outcome.itemDeliveryStatus() != null)
                    ? outcome.itemDeliveryStatus() : ItemDeliveryStatus.PENDING;
            bp.setItemDeliveryStatus(itemStatus);
            if (outcome != null && outcome.outcomeNotes() != null) {
                bp.setOutcomeNotes(outcome.outcomeNotes());
            }
            bp.deactivate();
            bookingParcelRepository.save(bp);

            // Preserves actual doorstep custody state: parcel transitions to DELIVERY_FAILED.
            // RETURNED_TO_STORAGE occurs strictly upon reception re-intake (ParcelIntake RETURN_TO_STORAGE).
            parcel.setStatus(ParcelStatus.DELIVERY_FAILED);
            parcelRepository.save(parcel);

            parcelHistoryRepository.save(new ParcelHistory(
                    society, parcel, oldStatus, ParcelStatus.DELIVERY_FAILED,
                    runner, runner.getRole(), "Delivery attempt failed at doorstep: " + command.attemptStatus()));
        }

        // 10. Complete assignment & transition booking status to FAILED
        assignment.complete();
        deliveryAssignmentRepository.save(assignment);

        booking.setStatus(BookingStatus.FAILED);
        deliveryBookingRepository.save(booking);

        return savedAttempt;
    }

    /**
     * Trusted internal execution boundary for verified handover delivery completion.
     * Invoked exclusively by HandoverOtpVerificationService upon verified OTP proof.
     */
    @Transactional
    public DeliveryAttempt executeVerifiedHandover(
            DeliveryAssignment assignment,
            DeliveryBooking booking,
            User runner,
            AttemptStatus verifiedStatus,
            String runnerNotes,
            List<ParcelOutcomeItem> parcelOutcomes) {

        if (verifiedStatus != AttemptStatus.SUCCESSFUL_HANDOVER && verifiedStatus != AttemptStatus.PARTIAL_HANDOVER) {
            throw new InvalidDeliveryAttemptException("executeVerifiedHandover only accepts SUCCESSFUL_HANDOVER or PARTIAL_HANDOVER");
        }

        Society society = booking.getSociety();
        List<BookingParcel> bundledParcels = bookingParcelRepository.findBySocietyIdAndBookingId(society.getId(), booking.getId());

        validateVerifiedParcelOutcomes(booking, bundledParcels, verifiedStatus, parcelOutcomes);

        int count = deliveryAttemptRepository.countBySocietyIdAndBookingId(society.getId(), booking.getId());
        int attemptNumber = count + 1;

        DeliveryAttempt attempt = new DeliveryAttempt(
                society,
                booking,
                assignment,
                runner,
                attemptNumber,
                verifiedStatus,
                runnerNotes
        );
        DeliveryAttempt savedAttempt = deliveryAttemptRepository.save(attempt);

        Map<Long, ParcelOutcomeItem> outcomeMap = (parcelOutcomes != null) ? parcelOutcomes.stream()
                .collect(Collectors.toMap(ParcelOutcomeItem::parcelId, item -> item, (a, b) -> a)) : Map.of();

        LocalDateTime now = LocalDateTime.now();

        for (BookingParcel bp : bundledParcels) {
            Parcel parcel = bp.getParcel();
            ParcelOutcomeItem outcome = outcomeMap.get(parcel.getId());
            ParcelStatus oldStatus = parcel.getStatus();

            ItemDeliveryStatus itemStatus;
            String itemNotes = null;

            if (verifiedStatus == AttemptStatus.SUCCESSFUL_HANDOVER) {
                itemStatus = ItemDeliveryStatus.DELIVERED;
            } else {
                itemStatus = outcome != null ? outcome.itemDeliveryStatus() : ItemDeliveryStatus.PENDING;
                itemNotes = outcome != null ? outcome.outcomeNotes() : null;
            }

            bp.setItemDeliveryStatus(itemStatus);
            if (itemNotes != null) {
                bp.setOutcomeNotes(itemNotes);
            }
            bp.deactivate();
            bookingParcelRepository.save(bp);

            if (itemStatus == ItemDeliveryStatus.DELIVERED) {
                parcel.setStatus(ParcelStatus.DELIVERED_TO_DOORSTEP);
                parcel.setDeliveredAt(now);
                parcelRepository.save(parcel);

                parcelHistoryRepository.save(new ParcelHistory(
                        society, parcel, oldStatus, ParcelStatus.DELIVERED_TO_DOORSTEP,
                        runner, runner.getRole(),
                        "Handover OTP verified: parcel delivered to resident at doorstep"));
            } else {
                parcel.setStatus(ParcelStatus.DELIVERY_FAILED);
                parcelRepository.save(parcel);

                parcelHistoryRepository.save(new ParcelHistory(
                        society, parcel, oldStatus, ParcelStatus.DELIVERY_FAILED,
                        runner, runner.getRole(),
                        "Handover OTP verified: item rejected/failed at doorstep (" + itemStatus + ")"));
            }
        }

        assignment.complete();
        deliveryAssignmentRepository.save(assignment);

        if (verifiedStatus == AttemptStatus.SUCCESSFUL_HANDOVER) {
            booking.setStatus(BookingStatus.COMPLETED);
            booking.setCompletedAt(now);
        } else {
            booking.setStatus(BookingStatus.FAILED);
        }
        deliveryBookingRepository.save(booking);

        return savedAttempt;
    }

    /**
     * Trusted internal execution boundary for recording lockout failure attempt.
     * Invoked exclusively by HandoverOtpVerificationService when 3 failed attempts are reached.
     */
    @Transactional
    public DeliveryAttempt recordLockoutAttempt(
            DeliveryAssignment assignment,
            DeliveryBooking booking,
            User runner,
            String runnerNotes) {

        Society society = booking.getSociety();
        int count = deliveryAttemptRepository.countBySocietyIdAndBookingId(society.getId(), booking.getId());
        int attemptNumber = count + 1;

        DeliveryAttempt attempt = new DeliveryAttempt(
                society,
                booking,
                assignment,
                runner,
                attemptNumber,
                AttemptStatus.INCORRECT_OTP_LIMIT,
                runnerNotes
        );
        return deliveryAttemptRepository.save(attempt);
    }

    /**
     * Validates outcome items for verified handover execution.
     */
    private void validateVerifiedParcelOutcomes(
            DeliveryBooking booking,
            List<BookingParcel> bundledParcels,
            AttemptStatus verifiedStatus,
            List<ParcelOutcomeItem> outcomes) {

        if (verifiedStatus == AttemptStatus.SUCCESSFUL_HANDOVER) {
            if (outcomes != null && !outcomes.isEmpty()) {
                for (ParcelOutcomeItem item : outcomes) {
                    if (item.itemDeliveryStatus() != ItemDeliveryStatus.DELIVERED) {
                        throw new InvalidDeliveryAttemptException("SUCCESSFUL_HANDOVER cannot have non-DELIVERED item: " + item.itemDeliveryStatus());
                    }
                }
            }
            return;
        }

        // PARTIAL_HANDOVER validation
        if (outcomes == null || outcomes.isEmpty()) {
            throw new InvalidDeliveryAttemptException("Partial handover requires explicit outcome items");
        }

        java.util.Set<Long> outcomeParcelIds = new java.util.HashSet<>();
        boolean hasDelivered = false;
        boolean hasFailed = false;

        for (ParcelOutcomeItem item : outcomes) {
            if (item.parcelId() == null) {
                throw new InvalidDeliveryAttemptException("Parcel outcome parcelId must not be null");
            }
            if (!outcomeParcelIds.add(item.parcelId())) {
                throw new InvalidDeliveryAttemptException("Duplicate parcel ID in outcome list: " + item.parcelId());
            }
            if (item.itemDeliveryStatus() == null) {
                throw new InvalidDeliveryAttemptException("Item delivery status must not be null for parcel: " + item.parcelId());
            }
            if (item.itemDeliveryStatus() == ItemDeliveryStatus.PENDING) {
                throw new InvalidDeliveryAttemptException("Item delivery status cannot be PENDING in partial handover for parcel: " + item.parcelId());
            }
            if (item.itemDeliveryStatus() == ItemDeliveryStatus.DELIVERED) {
                hasDelivered = true;
            } else if (item.itemDeliveryStatus() == ItemDeliveryStatus.FAILED_DAMAGED
                    || item.itemDeliveryStatus() == ItemDeliveryStatus.REJECTED_BY_RESIDENT) {
                hasFailed = true;
            } else {
                throw new InvalidDeliveryAttemptException("Unsupported item delivery status: " + item.itemDeliveryStatus());
            }
        }

        java.util.Set<Long> bundledParcelIds = bundledParcels.stream()
                .map(bp -> bp.getParcel().getId())
                .collect(Collectors.toSet());

        if (outcomeParcelIds.size() != bundledParcels.size() || !outcomeParcelIds.equals(bundledParcelIds)) {
            throw new InvalidDeliveryAttemptException("Partial handover must provide an outcome for every parcel in booking " + booking.getId());
        }

        for (BookingParcel bp : bundledParcels) {
            if (bp.getParcel().getStatus() == ParcelStatus.DELIVERED_TO_DOORSTEP) {
                throw new InvalidDeliveryAttemptException("Cannot overwrite outcome for previously delivered parcel: " + bp.getParcel().getId());
            }
        }

        if (!hasDelivered || !hasFailed) {
            throw new InvalidDeliveryAttemptException("Partial handover must include both delivered and rejected/failed parcels");
        }
    }

    /**
     * Strict pre-validation for parcel outcomes ensuring complete, non-null, and non-overlapping outcomes.
     */
    private void validateParcelOutcomes(DeliveryBooking booking, List<BookingParcel> bundledParcels, DeliveryAttemptRecordCommand command) {
        if (command.attemptStatus() == AttemptStatus.PARTIAL_HANDOVER) {
            if (command.parcelOutcomes() == null || command.parcelOutcomes().isEmpty()) {
                throw new InvalidDeliveryAttemptException("Partial handover requires explicit outcome items");
            }

            java.util.Set<Long> outcomeParcelIds = new java.util.HashSet<>();
            boolean hasDelivered = false;
            boolean hasFailed = false;

            for (ParcelOutcomeItem item : command.parcelOutcomes()) {
                if (item.parcelId() == null) {
                    throw new InvalidDeliveryAttemptException("Parcel outcome parcelId must not be null");
                }
                if (!outcomeParcelIds.add(item.parcelId())) {
                    throw new InvalidDeliveryAttemptException("Duplicate parcel ID in outcome list: " + item.parcelId());
                }
                if (item.itemDeliveryStatus() == null) {
                    throw new InvalidDeliveryAttemptException("Item delivery status must not be null for parcel: " + item.parcelId());
                }
                if (item.itemDeliveryStatus() == ItemDeliveryStatus.PENDING) {
                    throw new InvalidDeliveryAttemptException("Item delivery status cannot be PENDING in partial handover for parcel: " + item.parcelId());
                }
                if (item.itemDeliveryStatus() == ItemDeliveryStatus.DELIVERED) {
                    hasDelivered = true;
                } else if (item.itemDeliveryStatus() == ItemDeliveryStatus.FAILED_DAMAGED
                        || item.itemDeliveryStatus() == ItemDeliveryStatus.REJECTED_BY_RESIDENT) {
                    hasFailed = true;
                } else {
                    throw new InvalidDeliveryAttemptException("Unsupported item delivery status: " + item.itemDeliveryStatus());
                }
            }

            java.util.Set<Long> bundledParcelIds = bundledParcels.stream()
                    .map(bp -> bp.getParcel().getId())
                    .collect(Collectors.toSet());

            if (outcomeParcelIds.size() != bundledParcels.size() || !outcomeParcelIds.equals(bundledParcelIds)) {
                throw new InvalidDeliveryAttemptException("Partial handover must provide an outcome for every parcel in booking " + booking.getId());
            }

            for (BookingParcel bp : bundledParcels) {
                if (bp.getParcel().getStatus() == ParcelStatus.DELIVERED_TO_DOORSTEP) {
                    throw new InvalidDeliveryAttemptException("Cannot overwrite outcome for previously delivered parcel: " + bp.getParcel().getId());
                }
            }

            if (!hasDelivered || !hasFailed) {
                throw new InvalidDeliveryAttemptException("Partial handover must include both delivered and rejected/failed parcels");
            }
        }
    }
}

