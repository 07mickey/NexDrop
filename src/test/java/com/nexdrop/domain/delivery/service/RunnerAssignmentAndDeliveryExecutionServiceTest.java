package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.dto.DeliveryAttemptRecordCommand;
import com.nexdrop.domain.delivery.dto.ParcelOutcomeItem;
import com.nexdrop.domain.delivery.dto.RunnerAssignmentCommand;
import com.nexdrop.domain.delivery.exception.InvalidDeliveryAttemptException;
import com.nexdrop.domain.delivery.exception.InvalidRunnerAssignmentException;
import com.nexdrop.domain.delivery.model.AssignmentStatus;
import com.nexdrop.domain.delivery.model.AttemptStatus;
import com.nexdrop.domain.delivery.model.BookingParcel;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.BookingType;
import com.nexdrop.domain.delivery.model.DeliveryAssignment;
import com.nexdrop.domain.delivery.model.DeliveryAttempt;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.model.DeliverySlot;
import com.nexdrop.domain.delivery.model.ItemDeliveryStatus;
import com.nexdrop.domain.delivery.repository.BookingParcelRepository;
import com.nexdrop.domain.delivery.repository.DeliveryAssignmentRepository;
import com.nexdrop.domain.delivery.repository.DeliveryAttemptRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelHistory;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Building;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Runner Assignment & Delivery Execution Service Integration Tests (C8)")
class RunnerAssignmentAndDeliveryExecutionServiceTest {

    @Autowired
    private SocietyRepository societyRepository;
    @Autowired
    private BuildingRepository buildingRepository;
    @Autowired
    private ApartmentUnitRepository unitRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ParcelRepository parcelRepository;
    @Autowired
    private ParcelHistoryRepository parcelHistoryRepository;
    @Autowired
    private DeliverySlotRepository deliverySlotRepository;
    @Autowired
    private DeliveryBookingRepository deliveryBookingRepository;
    @Autowired
    private BookingParcelRepository bookingParcelRepository;
    @Autowired
    private DeliveryAssignmentRepository deliveryAssignmentRepository;
    @Autowired
    private DeliveryAttemptRepository deliveryAttemptRepository;
    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired
    private RunnerAssignmentService runnerAssignmentService;
    @Autowired
    private DeliveryAttemptService deliveryAttemptService;

    private Society society;
    private Building building;
    private ApartmentUnit unit;
    private User resident;
    private User receptionStaff;
    private User adminStaff;
    private User runner1;
    private User runner2;
    private DeliverySlot slot;
    private Parcel parcel1;
    private Parcel parcel2;
    private DeliveryBooking booking;

    @BeforeEach
    void setUp() {
        tearDown();
        society = societyRepository.save(new Society("Palm Meadows", "PM-01", "Airport Road", "Bengaluru"));
        building = buildingRepository.save(new Building(society, "Block A", 5));
        unit = unitRepository.save(new ApartmentUnit(society, building, "A-101", 1));

        resident = userRepository.save(new User(society, unit, "+919876543210", "res@pm.com", "hash", "Resident One", UserRole.RESIDENT));
        receptionStaff = userRepository.save(new User(society, null, "+919876543211", "rec@pm.com", "hash", "Reception Staff", UserRole.RECEPTION));
        adminStaff = userRepository.save(new User(society, null, "+919876543212", "adm@pm.com", "hash", "Admin Staff", UserRole.ADMIN));
        runner1 = userRepository.save(new User(society, null, "+919876543213", "run1@pm.com", "hash", "Runner One", UserRole.RUNNER));
        runner2 = userRepository.save(new User(society, null, "+919876543214", "run2@pm.com", "hash", "Runner Two", UserRole.RUNNER));

        slot = deliverySlotRepository.save(new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(14, 0), LocalTime.of(16, 0), 5));

        parcel1 = parcelRepository.save(new Parcel(society, unit, resident, "TRK-001", "Amazon"));
        parcel1.setStatus(ParcelStatus.SCHEDULED_FOR_DELIVERY);
        parcel1 = parcelRepository.save(parcel1);

        parcel2 = parcelRepository.save(new Parcel(society, unit, resident, "TRK-002", "Flipkart"));
        parcel2.setStatus(ParcelStatus.SCHEDULED_FOR_DELIVERY);
        parcel2 = parcelRepository.save(parcel2);

        DeliveryBooking unpersisted = new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                "ca978112ca1bbdcafac231b39a23dc4da786eff8147c4e72b9807785afee48bb"
        );
        unpersisted.setDeliveryNotes("Please ring bell");
        booking = deliveryBookingRepository.save(unpersisted);

        bookingParcelRepository.save(new BookingParcel(booking, parcel1, society, unit));
        bookingParcelRepository.save(new BookingParcel(booking, parcel2, society, unit));
    }

    @AfterEach
    void tearDown() {
        deliveryAttemptRepository.deleteAll();
        deliveryAssignmentRepository.deleteAll();
        bookingParcelRepository.deleteAll();
        deliveryBookingRepository.deleteAll();
        deliverySlotRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM parcel_history");
        parcelRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM staff_invitations");
        jdbcTemplate.update("DELETE FROM account_audit_logs");
        jdbcTemplate.update("DELETE FROM platform_audit_logs");
        userRepository.deleteAll();
        unitRepository.deleteAll();
        buildingRepository.deleteAll();
        societyRepository.deleteAll();
    }

    // ==========================================
    // Runner Assignment & Dispatch Actor Tests
    // ==========================================

    @Test
    @DisplayName("Should successfully assign runner, dispatch parcels, and record assignedByUser as history actor")
    void shouldAssignRunnerSuccessfully() {
        RunnerAssignmentCommand command = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());

        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(command);

        assertThat(assignment).isNotNull();
        assertThat(assignment.getId()).isNotNull();
        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.ASSIGNED);
        assertThat(assignment.getRunner().getId()).isEqualTo(runner1.getId());
        assertThat(assignment.getAssignedByUser().getId()).isEqualTo(receptionStaff.getId());
        assertThat(assignment.getAssignedAt()).isNotNull();

        // Booking status must transition to DISPATCHED
        DeliveryBooking updatedBooking = deliveryBookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(updatedBooking.getStatus()).isEqualTo(BookingStatus.DISPATCHED);
        assertThat(updatedBooking.getDispatchedAt()).isNotNull();

        // Bundled parcels must transition to OUT_FOR_DELIVERY
        Parcel updatedParcel1 = parcelRepository.findById(parcel1.getId()).orElseThrow();
        Parcel updatedParcel2 = parcelRepository.findById(parcel2.getId()).orElseThrow();
        assertThat(updatedParcel1.getStatus()).isEqualTo(ParcelStatus.OUT_FOR_DELIVERY);
        assertThat(updatedParcel2.getStatus()).isEqualTo(ParcelStatus.OUT_FOR_DELIVERY);

        // ParcelHistory must attribute the dispatch action to the assigning user (receptionStaff), NOT runner
        List<ParcelHistory> historyList = parcelHistoryRepository.findBySocietyIdAndActorId(society.getId(), receptionStaff.getId());
        assertThat(historyList).hasSize(2);
        assertThat(historyList).allMatch(h -> h.getToStatus() == ParcelStatus.OUT_FOR_DELIVERY);
        assertThat(historyList).allMatch(h -> h.getActor().getId().equals(receptionStaff.getId()));
        assertThat(historyList).allMatch(h -> h.getActorRole() == UserRole.RECEPTION);
        assertThat(historyList).allMatch(h -> h.getActionDescription().contains("runner " + runner1.getFullName()));
    }

    @Test
    @DisplayName("Regression: Dispatch history must attribute actor to assignedByUser (supervisor), never runner")
    void shouldRecordAssignedByUserAsDispatchActorInParcelHistory() {
        RunnerAssignmentCommand command = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), adminStaff.getId());

        runnerAssignmentService.assignRunner(command);

        // Runner must have 0 history records for dispatch
        List<ParcelHistory> runnerHistory = parcelHistoryRepository.findBySocietyIdAndActorId(society.getId(), runner1.getId());
        assertThat(runnerHistory).isEmpty();

        // Admin staff must be the recorded actor
        List<ParcelHistory> adminHistory = parcelHistoryRepository.findBySocietyIdAndActorId(society.getId(), adminStaff.getId());
        assertThat(adminHistory).hasSize(2);
        assertThat(adminHistory).allMatch(h -> h.getActorRole() == UserRole.ADMIN);
    }

    @Test
    @DisplayName("Should support assignment by ADMIN staff")
    void shouldSupportAssignmentByAdmin() {
        RunnerAssignmentCommand command = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), adminStaff.getId());

        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(command);
        assertThat(assignment.getAssignedByUser().getId()).isEqualTo(adminStaff.getId());
    }

    @Test
    @DisplayName("Should reject assignment if assigner is not RECEPTION or ADMIN")
    void shouldRejectAssignmentByUnauthorizedUser() {
        RunnerAssignmentCommand command = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), resident.getId());

        assertThatThrownBy(() -> runnerAssignmentService.assignRunner(command))
                .isInstanceOf(InvalidRunnerAssignmentException.class)
                .hasMessageContaining("Only RECEPTION or ADMIN staff can assign delivery runners");
    }

    @Test
    @DisplayName("Should reject assignment if target user does not have RUNNER role")
    void shouldRejectAssignmentToNonRunnerUser() {
        RunnerAssignmentCommand command = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), resident.getId(), receptionStaff.getId());

        assertThatThrownBy(() -> runnerAssignmentService.assignRunner(command))
                .isInstanceOf(InvalidRunnerAssignmentException.class)
                .hasMessageContaining("does not have the RUNNER role");
    }

    @Test
    @DisplayName("Should reject assignment if runner belongs to different society")
    void shouldRejectAssignmentToDifferentSocietyRunner() {
        Society otherSociety = societyRepository.save(new Society("Other Soc", "OTH-01", "Other Road", "City"));
        User otherRunner = userRepository.save(new User(otherSociety, null, "+919876543299", "otherrun@other.com", "hash", "Other Runner", UserRole.RUNNER));

        RunnerAssignmentCommand command = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), otherRunner.getId(), receptionStaff.getId());

        assertThatThrownBy(() -> runnerAssignmentService.assignRunner(command))
                .isInstanceOf(InvalidRunnerAssignmentException.class)
                .hasMessageContaining("Runner does not belong to society");
    }

    @Test
    @DisplayName("Should reject assignment if booking is SELF_PICKUP")
    void shouldRejectAssignmentForSelfPickupBooking() {
        DeliveryBooking selfPickupBooking = deliveryBookingRepository.save(new DeliveryBooking(
                society, null, unit, resident, BookingType.SELF_PICKUP,
                "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
                "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc"
        ));

        RunnerAssignmentCommand command = new RunnerAssignmentCommand(
                society.getId(), selfPickupBooking.getId(), runner1.getId(), receptionStaff.getId());

        assertThatThrownBy(() -> runnerAssignmentService.assignRunner(command))
                .isInstanceOf(InvalidRunnerAssignmentException.class)
                .hasMessageContaining("Cannot assign runner to SELF_PICKUP booking");
    }

    @Test
    @DisplayName("Should reject assignment if booking is in terminal status (CANCELLED / COMPLETED / FAILED)")
    void shouldRejectAssignmentForTerminalBooking() {
        booking.setStatus(BookingStatus.CANCELLED);
        deliveryBookingRepository.save(booking);

        RunnerAssignmentCommand command = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());

        assertThatThrownBy(() -> runnerAssignmentService.assignRunner(command))
                .isInstanceOf(InvalidRunnerAssignmentException.class)
                .hasMessageContaining("Cannot assign runner to booking in terminal status");
    }

    @Test
    @DisplayName("Reassignment protocol: previous active assignment marked REASSIGNED and new one created")
    void shouldHandleRunnerReassignmentProtocol() {
        // First assignment to runner 1
        RunnerAssignmentCommand command1 = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());
        DeliveryAssignment assignment1 = runnerAssignmentService.assignRunner(command1);
        assertThat(assignment1.getStatus()).isEqualTo(AssignmentStatus.ASSIGNED);

        // Reassign to runner 2
        RunnerAssignmentCommand command2 = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner2.getId(), receptionStaff.getId());
        DeliveryAssignment assignment2 = runnerAssignmentService.assignRunner(command2);

        // Verify assignment 1 is REASSIGNED
        DeliveryAssignment reloaded1 = deliveryAssignmentRepository.findById(assignment1.getId()).orElseThrow();
        assertThat(reloaded1.getStatus()).isEqualTo(AssignmentStatus.REASSIGNED);
        assertThat(reloaded1.getCompletedAt()).isNotNull();

        // Verify assignment 2 is ASSIGNED to runner 2
        assertThat(assignment2.getId()).isNotEqualTo(assignment1.getId());
        assertThat(assignment2.getStatus()).isEqualTo(AssignmentStatus.ASSIGNED);
        assertThat(assignment2.getRunner().getId()).isEqualTo(runner2.getId());
    }

    // ==========================================
    // Anti-Bypass Security Boundary Tests
    // ==========================================

    @Test
    @DisplayName("Anti-Bypass: SUCCESSFUL_HANDOVER must be rejected without verified Handover OTP and leave state unchanged")
    void shouldRejectUnverifiedSuccessfulHandoverAndLeaveStateUnchanged() {
        RunnerAssignmentCommand assignCmd = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());
        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(assignCmd);

        DeliveryAttemptRecordCommand attemptCmd = new DeliveryAttemptRecordCommand(
                society.getId(),
                assignment.getId(),
                booking.getId(),
                runner1.getId(),
                AttemptStatus.SUCCESSFUL_HANDOVER,
                "Bypassed delivery claim",
                List.of(
                        new ParcelOutcomeItem(parcel1.getId(), ItemDeliveryStatus.DELIVERED, null),
                        new ParcelOutcomeItem(parcel2.getId(), ItemDeliveryStatus.DELIVERED, null)
                )
        );

        // Must reject without verified Handover OTP
        assertThatThrownBy(() -> deliveryAttemptService.recordDeliveryAttempt(attemptCmd))
                .isInstanceOf(InvalidDeliveryAttemptException.class)
                .hasMessageContaining("without verified Handover OTP credentials");

        // Verify database state remains completely unchanged (NO bypass)
        DeliveryBooking reloadedBooking = deliveryBookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(reloadedBooking.getStatus()).isEqualTo(BookingStatus.DISPATCHED);

        DeliveryAssignment reloadedAssignment = deliveryAssignmentRepository.findById(assignment.getId()).orElseThrow();
        assertThat(reloadedAssignment.getStatus()).isEqualTo(AssignmentStatus.ASSIGNED);

        Parcel reloadedParcel1 = parcelRepository.findById(parcel1.getId()).orElseThrow();
        assertThat(reloadedParcel1.getStatus()).isEqualTo(ParcelStatus.OUT_FOR_DELIVERY);
        assertThat(reloadedParcel1.getDeliveredAt()).isNull();

        BookingParcel bp1 = bookingParcelRepository.findBySocietyIdAndBookingId(society.getId(), booking.getId()).get(0);
        assertThat(bp1.getItemDeliveryStatus()).isEqualTo(ItemDeliveryStatus.PENDING);
        assertThat(bp1.getActiveParcelId()).isNotNull();

        // No delivery history record inserted
        List<ParcelHistory> deliveredHistories = parcelHistoryRepository.findBySocietyIdAndParcelIdOrderByCreatedAtAsc(society.getId(), parcel1.getId())
                .stream().filter(h -> h.getToStatus() == ParcelStatus.DELIVERED_TO_DOORSTEP).toList();
        assertThat(deliveredHistories).isEmpty();
    }

    @Test
    @DisplayName("Anti-Bypass: PARTIAL_HANDOVER must be rejected without verified Handover OTP and leave state unchanged")
    void shouldRejectUnverifiedPartialHandoverAndLeaveStateUnchanged() {
        RunnerAssignmentCommand assignCmd = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());
        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(assignCmd);

        DeliveryAttemptRecordCommand attemptCmd = new DeliveryAttemptRecordCommand(
                society.getId(),
                assignment.getId(),
                booking.getId(),
                runner1.getId(),
                AttemptStatus.PARTIAL_HANDOVER,
                "Partial bypass claim",
                List.of(
                        new ParcelOutcomeItem(parcel1.getId(), ItemDeliveryStatus.DELIVERED, null),
                        new ParcelOutcomeItem(parcel2.getId(), ItemDeliveryStatus.REJECTED_BY_RESIDENT, "Box open")
                )
        );

        assertThatThrownBy(() -> deliveryAttemptService.recordDeliveryAttempt(attemptCmd))
                .isInstanceOf(InvalidDeliveryAttemptException.class)
                .hasMessageContaining("without verified Handover OTP credentials");

        // Booking remains DISPATCHED
        DeliveryBooking reloadedBooking = deliveryBookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(reloadedBooking.getStatus()).isEqualTo(BookingStatus.DISPATCHED);
    }

    @Test
    @DisplayName("Anti-Bypass: INCORRECT_OTP_LIMIT must be rejected without verified Handover OTP lockout proof")
    void shouldRejectUnverifiedIncorrectOtpLimitAndLeaveStateUnchanged() {
        RunnerAssignmentCommand assignCmd = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());
        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(assignCmd);

        DeliveryAttemptRecordCommand attemptCmd = new DeliveryAttemptRecordCommand(
                society.getId(),
                assignment.getId(),
                booking.getId(),
                runner1.getId(),
                AttemptStatus.INCORRECT_OTP_LIMIT,
                "Faked lockout claim",
                List.of()
        );

        assertThatThrownBy(() -> deliveryAttemptService.recordDeliveryAttempt(attemptCmd))
                .isInstanceOf(InvalidDeliveryAttemptException.class)
                .hasMessageContaining("without verified Handover OTP credentials");
    }

    // ==========================================
    // Physical Doorstep Visit Attempt Tests
    // ==========================================

    @Test
    @DisplayName("Should record failed attempt (RESIDENT_UNAVAILABLE) and transition parcels to DELIVERY_FAILED (not RETURNED_TO_STORAGE)")
    void shouldRecordFailedAttemptWhenResidentUnavailableAndSetDeliveryFailed() {
        RunnerAssignmentCommand assignCmd = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());
        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(assignCmd);

        DeliveryAttemptRecordCommand attemptCmd = new DeliveryAttemptRecordCommand(
                society.getId(),
                assignment.getId(),
                booking.getId(),
                runner1.getId(),
                AttemptStatus.RESIDENT_UNAVAILABLE,
                "Door locked, resident did not answer calls",
                List.of()
        );

        DeliveryAttempt attempt = deliveryAttemptService.recordDeliveryAttempt(attemptCmd);
        assertThat(attempt.getAttemptStatus()).isEqualTo(AttemptStatus.RESIDENT_UNAVAILABLE);
        assertThat(attempt.getAttemptNumber()).isEqualTo(1);

        // Booking marked FAILED
        DeliveryBooking failedBooking = deliveryBookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(failedBooking.getStatus()).isEqualTo(BookingStatus.FAILED);

        // Assignment marked COMPLETED
        DeliveryAssignment completedAssignment = deliveryAssignmentRepository.findById(assignment.getId()).orElseThrow();
        assertThat(completedAssignment.getStatus()).isEqualTo(AssignmentStatus.COMPLETED);

        // Both parcels marked DELIVERY_FAILED (Preserving doorstep custody: NOT returned to storage yet)
        Parcel p1 = parcelRepository.findById(parcel1.getId()).orElseThrow();
        Parcel p2 = parcelRepository.findById(parcel2.getId()).orElseThrow();
        assertThat(p1.getStatus()).isEqualTo(ParcelStatus.DELIVERY_FAILED);
        assertThat(p2.getStatus()).isEqualTo(ParcelStatus.DELIVERY_FAILED);

        // Active parcel pointers cleared
        List<BookingParcel> bParcels = bookingParcelRepository.findByBookingId(booking.getId());
        assertThat(bParcels).allMatch(bp -> bp.getActiveParcelId() == null);

        // Parcel history records runner as doorstep attempt actor
        List<ParcelHistory> h1 = parcelHistoryRepository.findBySocietyIdAndParcelIdOrderByCreatedAtAsc(society.getId(), parcel1.getId());
        assertThat(h1).hasSize(2);
        assertThat(h1.get(1).getToStatus()).isEqualTo(ParcelStatus.DELIVERY_FAILED);
        assertThat(h1.get(1).getActor().getId()).isEqualTo(runner1.getId());
        assertThat(h1.get(1).getActorRole()).isEqualTo(UserRole.RUNNER);
    }

    @Test
    @DisplayName("Should record failed attempt (RESIDENT_REFUSED) and transition parcels to DELIVERY_FAILED")
    void shouldRecordFailedAttemptWhenResidentRefused() {
        RunnerAssignmentCommand assignCmd = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());
        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(assignCmd);

        DeliveryAttemptRecordCommand attemptCmd = new DeliveryAttemptRecordCommand(
                society.getId(),
                assignment.getId(),
                booking.getId(),
                runner1.getId(),
                AttemptStatus.RESIDENT_REFUSED,
                "Resident declined delivery today",
                List.of()
        );

        DeliveryAttempt attempt = deliveryAttemptService.recordDeliveryAttempt(attemptCmd);
        assertThat(attempt.getAttemptStatus()).isEqualTo(AttemptStatus.RESIDENT_REFUSED);

        Parcel p1 = parcelRepository.findById(parcel1.getId()).orElseThrow();
        assertThat(p1.getStatus()).isEqualTo(ParcelStatus.DELIVERY_FAILED);
    }

    @Test
    @DisplayName("Lifecycle: Failed booking is terminal and rejects subsequent delivery attempts")
    void shouldRejectDeliveryAttemptOnTerminalFailedBooking() {
        RunnerAssignmentCommand assignCmd = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());
        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(assignCmd);

        DeliveryAttemptRecordCommand attemptCmd = new DeliveryAttemptRecordCommand(
                society.getId(), assignment.getId(), booking.getId(), runner1.getId(),
                AttemptStatus.RESIDENT_UNAVAILABLE, "First visit failed", List.of());
        deliveryAttemptService.recordDeliveryAttempt(attemptCmd);

        // Second attempt on terminal FAILED booking must fail
        DeliveryAttemptRecordCommand retryCmd = new DeliveryAttemptRecordCommand(
                society.getId(), assignment.getId(), booking.getId(), runner1.getId(),
                AttemptStatus.RESIDENT_UNAVAILABLE, "Second visit", List.of());

        assertThatThrownBy(() -> deliveryAttemptService.recordDeliveryAttempt(retryCmd))
                .isInstanceOf(InvalidDeliveryAttemptException.class)
                .hasMessageContaining("Cannot record attempt against inactive assignment");
    }

    @Test
    @DisplayName("Lifecycle: Failed booking is terminal and rejects subsequent runner assignment")
    void shouldRejectRunnerAssignmentOnTerminalFailedBooking() {
        booking.setStatus(BookingStatus.FAILED);
        deliveryBookingRepository.save(booking);

        RunnerAssignmentCommand assignCmd = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());

        assertThatThrownBy(() -> runnerAssignmentService.assignRunner(assignCmd))
                .isInstanceOf(InvalidRunnerAssignmentException.class)
                .hasMessageContaining("Cannot assign runner to booking in terminal status: FAILED");
    }

    @Test
    @DisplayName("Invariant C8: Should reject attempt when runner does not match assigned runner")
    void shouldEnforceC8MismatchedRunner() {
        RunnerAssignmentCommand assignCmd = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());
        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(assignCmd);

        DeliveryAttemptRecordCommand attemptCmd = new DeliveryAttemptRecordCommand(
                society.getId(),
                assignment.getId(),
                booking.getId(),
                runner2.getId(), // Runner 2 attempting with Runner 1's assignment!
                AttemptStatus.RESIDENT_UNAVAILABLE,
                "Spoofed runner attempt",
                List.of()
        );

        assertThatThrownBy(() -> deliveryAttemptService.recordDeliveryAttempt(attemptCmd))
                .isInstanceOf(InvalidDeliveryAttemptException.class)
                .hasMessageContaining("(C8 violation)");
    }

    @Test
    @DisplayName("Invariant C8: Should reject attempt when booking does not match assigned booking")
    void shouldEnforceC8MismatchedBooking() {
        RunnerAssignmentCommand assignCmd = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());
        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(assignCmd);

        DeliveryBooking otherBooking = deliveryBookingRepository.save(new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        ));

        DeliveryAttemptRecordCommand attemptCmd = new DeliveryAttemptRecordCommand(
                society.getId(),
                assignment.getId(),
                otherBooking.getId(), // Other booking ID!
                runner1.getId(),
                AttemptStatus.RESIDENT_UNAVAILABLE,
                "Mismatched booking attempt",
                List.of()
        );

        assertThatThrownBy(() -> deliveryAttemptService.recordDeliveryAttempt(attemptCmd))
                .isInstanceOf(InvalidDeliveryAttemptException.class)
                .hasMessageContaining("(C8 violation)");
    }

    @Test
    @DisplayName("Should reject attempt against inactive (already completed) assignment")
    void shouldRejectAttemptAgainstCompletedAssignment() {
        RunnerAssignmentCommand assignCmd = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner1.getId(), receptionStaff.getId());
        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(assignCmd);

        DeliveryAttemptRecordCommand attemptCmd = new DeliveryAttemptRecordCommand(
                society.getId(), assignment.getId(), booking.getId(), runner1.getId(),
                AttemptStatus.RESIDENT_UNAVAILABLE, "First visit", List.of());

        // First attempt succeeds and completes the assignment
        deliveryAttemptService.recordDeliveryAttempt(attemptCmd);

        // Second attempt on the same assignment must fail
        assertThatThrownBy(() -> deliveryAttemptService.recordDeliveryAttempt(attemptCmd))
                .isInstanceOf(InvalidDeliveryAttemptException.class)
                .hasMessageContaining("Cannot record attempt against inactive assignment");
    }
}
