package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.dto.RunnerAssignmentCommand;
import com.nexdrop.domain.delivery.exception.InvalidRunnerAssignmentException;
import com.nexdrop.domain.delivery.model.AssignmentStatus;
import com.nexdrop.domain.delivery.model.BookingParcel;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.BookingType;
import com.nexdrop.domain.delivery.model.DeliveryAssignment;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.repository.BookingParcelRepository;
import com.nexdrop.domain.delivery.repository.DeliveryAssignmentRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * Service managing staff runner assignments to confirmed doorstep delivery bookings.
 */
@Service
public class RunnerAssignmentService {

    private final SocietyRepository societyRepository;
    private final UserRepository userRepository;
    private final DeliveryBookingRepository deliveryBookingRepository;
    private final DeliveryAssignmentRepository deliveryAssignmentRepository;
    private final BookingParcelRepository bookingParcelRepository;
    private final ParcelRepository parcelRepository;
    private final ParcelHistoryRepository parcelHistoryRepository;

    public RunnerAssignmentService(
            SocietyRepository societyRepository,
            UserRepository userRepository,
            DeliveryBookingRepository deliveryBookingRepository,
            DeliveryAssignmentRepository deliveryAssignmentRepository,
            BookingParcelRepository bookingParcelRepository,
            ParcelRepository parcelRepository,
            ParcelHistoryRepository parcelHistoryRepository) {
        this.societyRepository = societyRepository;
        this.userRepository = userRepository;
        this.deliveryBookingRepository = deliveryBookingRepository;
        this.deliveryAssignmentRepository = deliveryAssignmentRepository;
        this.bookingParcelRepository = bookingParcelRepository;
        this.parcelRepository = parcelRepository;
        this.parcelHistoryRepository = parcelHistoryRepository;
    }

    /**
     * Assigns or reassigns a runner to a confirmed doorstep booking, updating booking and parcel statuses.
     * Executes in a single transactional boundary to guarantee all related records update consistently.
     *
     * @param command the runner assignment command
     * @return the created DeliveryAssignment entity
     */
    @Transactional
    public DeliveryAssignment assignRunner(RunnerAssignmentCommand command) {
        // 1. Validate tenant society
        Society society = societyRepository.findById(command.societyId())
                .orElseThrow(() -> new InvalidRunnerAssignmentException("Society not found: " + command.societyId()));

        // 2. Validate assigner / supervisor
        User assignedByUser = userRepository.findById(command.assignedByUserId())
                .orElseThrow(() -> new InvalidRunnerAssignmentException("Assigned-by user not found: " + command.assignedByUserId()));
        if (!assignedByUser.getSociety().getId().equals(society.getId())) {
            throw new InvalidRunnerAssignmentException("Assigner does not belong to society: " + society.getId());
        }
        if (assignedByUser.getRole() != UserRole.RECEPTION && assignedByUser.getRole() != UserRole.ADMIN) {
            throw new InvalidRunnerAssignmentException("Only RECEPTION or ADMIN staff can assign delivery runners");
        }

        // 3. Validate runner
        User runner = userRepository.findById(command.runnerId())
                .orElseThrow(() -> new InvalidRunnerAssignmentException("Runner not found: " + command.runnerId()));
        if (!runner.getSociety().getId().equals(society.getId())) {
            throw new InvalidRunnerAssignmentException("Runner does not belong to society: " + society.getId());
        }
        if (runner.getRole() != UserRole.RUNNER) {
            throw new InvalidRunnerAssignmentException("User " + command.runnerId() + " does not have the RUNNER role");
        }
        if (!runner.isActive()) {
            throw new InvalidRunnerAssignmentException("Runner " + command.runnerId() + " is deactivated and cannot receive new assignments");
        }

        // 4. Validate booking eligibility with pessimistic write lock
        DeliveryBooking booking = deliveryBookingRepository.findByIdAndSocietyIdWithLock(command.bookingId(), command.societyId())
                .orElseThrow(() -> new InvalidRunnerAssignmentException("Booking not found: " + command.bookingId()));

        if (booking.getBookingType() == BookingType.SELF_PICKUP) {
            throw new InvalidRunnerAssignmentException("Cannot assign runner to SELF_PICKUP booking (doorstep only)");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.COMPLETED
                || booking.getStatus() == BookingStatus.FAILED) {
            throw new InvalidRunnerAssignmentException("Cannot assign runner to booking in terminal status: " + booking.getStatus());
        }

        // 5. Handle existing active assignments (Reassignment protocol) with current-read locking
        List<DeliveryAssignment> activeAssignments = deliveryAssignmentRepository.findBySocietyIdAndBookingIdAndStatusInWithLock(
                society.getId(), booking.getId(), Set.of(AssignmentStatus.ASSIGNED, AssignmentStatus.ACCEPTED)
        );
        for (DeliveryAssignment existingAssignment : activeAssignments) {
            existingAssignment.reassign();
            deliveryAssignmentRepository.save(existingAssignment);
        }

        // 6. Create and persist new DeliveryAssignment
        DeliveryAssignment assignment = new DeliveryAssignment(society, booking, runner, assignedByUser);
        DeliveryAssignment savedAssignment = deliveryAssignmentRepository.save(assignment);

        // 7. Update booking status to DISPATCHED
        booking.setStatus(BookingStatus.DISPATCHED);
        booking.setDispatchedAt(LocalDateTime.now());
        deliveryBookingRepository.save(booking);

        // 8. Update bundled parcels to OUT_FOR_DELIVERY and append to parcel_history
        List<BookingParcel> bundledParcels = bookingParcelRepository.findBySocietyIdAndBookingId(society.getId(), booking.getId());
        for (BookingParcel bp : bundledParcels) {
            Parcel parcel = bp.getParcel();
            if (parcel.getStatus() != ParcelStatus.OUT_FOR_DELIVERY) {
                ParcelStatus fromStatus = parcel.getStatus();
                parcel.setStatus(ParcelStatus.OUT_FOR_DELIVERY);
                parcelRepository.save(parcel);

                ParcelHistory history = new ParcelHistory(
                        society,
                        parcel,
                        fromStatus,
                        ParcelStatus.OUT_FOR_DELIVERY,
                        assignedByUser,
                        assignedByUser.getRole(),
                        "Dispatched for doorstep delivery run with runner " + runner.getFullName()
                );
                parcelHistoryRepository.save(history);
            }
        }

        return savedAssignment;
    }
}

