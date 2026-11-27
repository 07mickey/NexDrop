package com.nexdrop.domain.delivery;

import com.nexdrop.domain.delivery.dto.DeliveryAttemptRecordCommand;
import com.nexdrop.domain.delivery.dto.ParcelOutcomeItem;
import com.nexdrop.domain.delivery.dto.RunnerAssignmentCommand;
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
import com.nexdrop.domain.delivery.service.DeliveryAttemptService;
import com.nexdrop.domain.delivery.service.RunnerAssignmentService;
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
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Live integration verification against MySQL 8.4.13 with ddl-auto: validate.
 * Verifies DeliveryAssignment, DeliveryAttempt persistence, and real MySQL constraint enforcement:
 * - Invariant C8: Composite foreign key fk_attempts_assignment_booking_runner_society
 *   FOREIGN KEY (assignment_id, booking_id, runner_id, society_id)
 *   REFERENCES delivery_assignments (id, booking_id, runner_id, society_id)
 * - Unique candidate key uk_assignment_booking_runner on MySQL
 * - End-to-end assignment, dispatch, visit execution, and parcel history audit trail
 */
@SpringBootTest(properties = "nexdrop.security.otp-master-key=hex:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = ".*mysql.*")
class MySqlDeliveryExecutionIntegrationVerificationTest {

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
    private RunnerAssignmentService runnerAssignmentService;
    @Autowired
    private DeliveryAttemptService deliveryAttemptService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUpDatabase() {
        cleanUpAndVerifyDatabaseIsClean();
    }

    @AfterEach
    void cleanUpAndVerifyDatabaseIsClean() {
        jdbcTemplate.update("DELETE FROM otp_access_logs");
        jdbcTemplate.update("DELETE FROM courier_otp_delegations");
        jdbcTemplate.update("DELETE FROM special_request_history");
        jdbcTemplate.update("DELETE FROM special_requests");
        jdbcTemplate.update("DELETE FROM delivery_attempts");
        jdbcTemplate.update("DELETE FROM handover_otps");
        jdbcTemplate.update("DELETE FROM delivery_assignments");
        jdbcTemplate.update("DELETE FROM booking_parcels");
        jdbcTemplate.update("DELETE FROM delivery_bookings");
        jdbcTemplate.update("DELETE FROM delivery_slots");
        jdbcTemplate.update("DELETE FROM notifications");
        jdbcTemplate.update("DELETE FROM parcel_photos");
        jdbcTemplate.update("DELETE FROM parcel_intakes");
        jdbcTemplate.update("DELETE FROM parcel_history");
        jdbcTemplate.update("DELETE FROM parcels");
        jdbcTemplate.update("DELETE FROM staff_invitations");
        jdbcTemplate.update("DELETE FROM account_audit_logs");
        jdbcTemplate.update("DELETE FROM platform_audit_logs");
        jdbcTemplate.update("DELETE FROM society_registration_requests");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM apartment_units");
        jdbcTemplate.update("DELETE FROM buildings");
        jdbcTemplate.update("DELETE FROM societies");

        Integer daCount = jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_attempts", Integer.class);
        Integer dasCount = jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_assignments", Integer.class);
        Integer bpCount = jdbcTemplate.queryForObject("SELECT count(*) FROM booking_parcels", Integer.class);
        Integer bCount = jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_bookings", Integer.class);
        Integer sCount = jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_slots", Integer.class);
        Integer phCount = jdbcTemplate.queryForObject("SELECT count(*) FROM parcel_history", Integer.class);
        Integer pCount = jdbcTemplate.queryForObject("SELECT count(*) FROM parcels", Integer.class);
        Integer uCount = jdbcTemplate.queryForObject("SELECT count(*) FROM users", Integer.class);

        assertThat(daCount).isZero();
        assertThat(dasCount).isZero();
        assertThat(bpCount).isZero();
        assertThat(bCount).isZero();
        assertThat(sCount).isZero();
        assertThat(phCount).isZero();
        assertThat(pCount).isZero();
        assertThat(uCount).isZero();
    }

    @Test
    @DisplayName("MySQL C8 Invariant: Composite FK physically rejects attempt with mismatched runner_id")
    void shouldPhysicallyRejectAttemptWithMismatchedRunnerViaCompositeFk() {
        Society society = societyRepository.save(new Society("Orchid Residency", "ORC-01", "Outer Ring Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Block 1", 5));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "101", 1));
        User resident = userRepository.save(new User(society, unit, "+919800112233", "res@orc.com", "hash", "Resident", UserRole.RESIDENT));
        User reception = userRepository.save(new User(society, null, "+919800112234", "rec@orc.com", "hash", "Reception", UserRole.RECEPTION));
        User assignedRunner = userRepository.save(new User(society, null, "+919800112235", "run1@orc.com", "hash", "Runner 1", UserRole.RUNNER));
        User rogueRunner = userRepository.save(new User(society, null, "+919800112236", "run2@orc.com", "hash", "Runner 2", UserRole.RUNNER));

        DeliverySlot slot = deliverySlotRepository.save(new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 2));
        DeliveryBooking unpersistedBooking = new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                "ca978112ca1bbdcafac231b39a23dc4da786eff8147c4e72b9807785afee48bb"
        );
        unpersistedBooking.setDeliveryNotes("Leave at door");
        DeliveryBooking booking = deliveryBookingRepository.save(unpersistedBooking);

        DeliveryAssignment assignment = deliveryAssignmentRepository.save(
                new DeliveryAssignment(society, booking, assignedRunner, reception));

        // Attempting to insert a delivery_attempts row pointing to assignment.getId(), but rogueRunner.getId()
        // MUST fail with MySQL Foreign Key violation on fk_attempts_assignment_booking_runner_society
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO delivery_attempts (society_id, booking_id, assignment_id, runner_id, attempt_number, attempt_status, runner_notes, attempt_timestamp) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, NOW())",
                society.getId(), booking.getId(), assignment.getId(), rogueRunner.getId(), 1, "SUCCESSFUL_HANDOVER", "Hacked attempt"
        )).isInstanceOf(DataAccessException.class)
          .hasMessageContaining("fk_attempts_assignment_booking_runner_society");
    }

    @Test
    @DisplayName("MySQL C8 Invariant: Composite FK physically rejects attempt with mismatched booking_id")
    void shouldPhysicallyRejectAttemptWithMismatchedBookingViaCompositeFk() {
        Society society = societyRepository.save(new Society("Orchid Residency", "ORC-01", "Outer Ring Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Block 1", 5));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "101", 1));
        User resident = userRepository.save(new User(society, unit, "+919800112233", "res@orc.com", "hash", "Resident", UserRole.RESIDENT));
        User reception = userRepository.save(new User(society, null, "+919800112234", "rec@orc.com", "hash", "Reception", UserRole.RECEPTION));
        User runner = userRepository.save(new User(society, null, "+919800112235", "run1@orc.com", "hash", "Runner 1", UserRole.RUNNER));

        DeliverySlot slot = deliverySlotRepository.save(new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 2));
        DeliveryBooking booking1 = deliveryBookingRepository.save(new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "1111111111111111111111111111111111111111111111111111111111111111",
                "2222222222222222222222222222222222222222222222222222222222222222"
        ));
        DeliveryBooking booking2 = deliveryBookingRepository.save(new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "3333333333333333333333333333333333333333333333333333333333333333",
                "4444444444444444444444444444444444444444444444444444444444444444"
        ));

        // Assignment is for booking 1
        DeliveryAssignment assignment = deliveryAssignmentRepository.save(
                new DeliveryAssignment(society, booking1, runner, reception));

        // Attempting to insert attempt row pointing to assignment.getId(), but booking2.getId()
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO delivery_attempts (society_id, booking_id, assignment_id, runner_id, attempt_number, attempt_status, runner_notes, attempt_timestamp) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, NOW())",
                society.getId(), booking2.getId(), assignment.getId(), runner.getId(), 1, "RESIDENT_UNAVAILABLE", "Mismatched booking"
        )).isInstanceOf(DataAccessException.class)
          .hasMessageContaining("fk_attempts_assignment_booking_runner_society");
    }

    @Test
    @DisplayName("MySQL C8 Invariant: Composite FK physically rejects attempt with mismatched society_id")
    void shouldPhysicallyRejectAttemptWithMismatchedSocietyViaCompositeFk() {
        Society society1 = societyRepository.save(new Society("Orchid Residency", "ORC-01", "Outer Ring Road", "Bengaluru"));
        Society society2 = societyRepository.save(new Society("Magnolia Heights", "MAG-01", "Sarjapur Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society1, "Block 1", 5));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society1, building, "101", 1));
        User resident = userRepository.save(new User(society1, unit, "+919800112233", "res@orc.com", "hash", "Resident", UserRole.RESIDENT));
        User reception = userRepository.save(new User(society1, null, "+919800112234", "rec@orc.com", "hash", "Reception", UserRole.RECEPTION));
        User runner = userRepository.save(new User(society1, null, "+919800112235", "run1@orc.com", "hash", "Runner 1", UserRole.RUNNER));

        DeliverySlot slot = deliverySlotRepository.save(new DeliverySlot(society1, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 2));
        DeliveryBooking booking = deliveryBookingRepository.save(new DeliveryBooking(
                society1, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "1111111111111111111111111111111111111111111111111111111111111111",
                "2222222222222222222222222222222222222222222222222222222222222222"
        ));

        DeliveryAssignment assignment = deliveryAssignmentRepository.save(
                new DeliveryAssignment(society1, booking, runner, reception));

        // Attempting to insert attempt row with society2.getId(), but assignment, booking, runner from society1
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO delivery_attempts (society_id, booking_id, assignment_id, runner_id, attempt_number, attempt_status, runner_notes, attempt_timestamp) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, NOW())",
                society2.getId(), booking.getId(), assignment.getId(), runner.getId(), 1, "RESIDENT_UNAVAILABLE", "Cross-society attempt"
        )).isInstanceOf(DataAccessException.class)
          .hasMessageContaining("fk_attempts_assignment_booking_runner_society");
    }

    @Test
    @DisplayName("MySQL: End-to-end runner assignment, dispatch, anti-bypass check, and doorstep failed visit execution")
    void shouldExecuteEndToEndRunnerAssignmentAndDeliveryExecutionOnMySql() {
        Society society = societyRepository.save(new Society("Lotus Park", "LP-01", "Whitefield", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Tower A", 10));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "304", 3));
        User resident = userRepository.save(new User(society, unit, "+919876540001", "res@lotus.com", "hash", "Resident", UserRole.RESIDENT));
        User reception = userRepository.save(new User(society, null, "+919876540002", "rec@lotus.com", "hash", "Staff", UserRole.RECEPTION));
        User runner = userRepository.save(new User(society, null, "+919876540003", "run@lotus.com", "hash", "Runner", UserRole.RUNNER));

        Parcel parcel = parcelRepository.save(new Parcel(society, unit, resident, "TRK-LP-99", "Bluedart"));
        parcel.setStatus(ParcelStatus.SCHEDULED_FOR_DELIVERY);
        parcel = parcelRepository.save(parcel);

        DeliverySlot slot = deliverySlotRepository.save(new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(16, 0), LocalTime.of(18, 0), 2));
        DeliveryBooking unpersistedBooking = new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                "ca978112ca1bbdcafac231b39a23dc4da786eff8147c4e72b9807785afee48bb"
        );
        unpersistedBooking.setDeliveryNotes("Tower A flat 304");
        DeliveryBooking booking = deliveryBookingRepository.save(unpersistedBooking);
        bookingParcelRepository.save(new BookingParcel(booking, parcel, society, unit));

        // 1. Assign runner (dispatches parcel)
        RunnerAssignmentCommand assignCmd = new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner.getId(), reception.getId());
        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(assignCmd);
        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.ASSIGNED);

        // Verify MySQL state after dispatch
        DeliveryBooking dispatchedBooking = deliveryBookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(dispatchedBooking.getStatus()).isEqualTo(BookingStatus.DISPATCHED);
        Parcel dispatchedParcel = parcelRepository.findById(parcel.getId()).orElseThrow();
        assertThat(dispatchedParcel.getStatus()).isEqualTo(ParcelStatus.OUT_FOR_DELIVERY);

        // Verify dispatch ParcelHistory record in MySQL: actor MUST be reception staff (supervisor), not runner
        List<ParcelHistory> dispatchHistory = parcelHistoryRepository.findBySocietyIdAndParcelIdOrderByCreatedAtAsc(society.getId(), parcel.getId());
        assertThat(dispatchHistory).hasSize(1);
        assertThat(dispatchHistory.get(0).getFromStatus()).isEqualTo(ParcelStatus.SCHEDULED_FOR_DELIVERY);
        assertThat(dispatchHistory.get(0).getToStatus()).isEqualTo(ParcelStatus.OUT_FOR_DELIVERY);
        assertThat(dispatchHistory.get(0).getActor().getId()).isEqualTo(reception.getId());
        assertThat(dispatchHistory.get(0).getActorRole()).isEqualTo(UserRole.RECEPTION);

        // 2. Anti-Bypass Security Boundary: Attempting to record unverified SUCCESSFUL_HANDOVER must be blocked
        DeliveryAttemptRecordCommand bypassCmd = new DeliveryAttemptRecordCommand(
                society.getId(),
                assignment.getId(),
                booking.getId(),
                runner.getId(),
                AttemptStatus.SUCCESSFUL_HANDOVER,
                "Bypass attempt",
                List.of(new ParcelOutcomeItem(parcel.getId(), ItemDeliveryStatus.DELIVERED, null))
        );
        assertThatThrownBy(() -> deliveryAttemptService.recordDeliveryAttempt(bypassCmd))
                .isInstanceOf(com.nexdrop.domain.delivery.exception.InvalidDeliveryAttemptException.class)
                .hasMessageContaining("Handover OTP verification");

        // Verify database state remains completely unchanged after bypass attempt was rejected
        assertThat(deliveryBookingRepository.findById(booking.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.DISPATCHED);
        assertThat(parcelRepository.findById(parcel.getId()).orElseThrow().getStatus())
                .isEqualTo(ParcelStatus.OUT_FOR_DELIVERY);
        assertThat(deliveryAssignmentRepository.findById(assignment.getId()).orElseThrow().getStatus())
                .isEqualTo(AssignmentStatus.ASSIGNED);
        assertThat(deliveryAttemptRepository.count()).isZero();
        assertThat(parcelHistoryRepository.findBySocietyIdAndParcelIdOrderByCreatedAtAsc(society.getId(), parcel.getId()))
                .hasSize(1);

        // 3. Record valid doorstep attempt (RESIDENT_UNAVAILABLE)
        DeliveryAttemptRecordCommand attemptCmd = new DeliveryAttemptRecordCommand(
                society.getId(),
                assignment.getId(),
                booking.getId(),
                runner.getId(),
                AttemptStatus.RESIDENT_UNAVAILABLE,
                "Resident door locked, no answer to phone call",
                List.of(new ParcelOutcomeItem(parcel.getId(), ItemDeliveryStatus.REJECTED_BY_RESIDENT, "Resident unavailable"))
        );
        DeliveryAttempt attempt = deliveryAttemptService.recordDeliveryAttempt(attemptCmd);
        assertThat(attempt.getId()).isNotNull();
        assertThat(attempt.getAttemptNumber()).isEqualTo(1);
        assertThat(attempt.getAttemptStatus()).isEqualTo(AttemptStatus.RESIDENT_UNAVAILABLE);

        // 4. Verify MySQL final state
        DeliveryBooking failedBooking = deliveryBookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(failedBooking.getStatus()).isEqualTo(BookingStatus.FAILED);

        DeliveryAssignment completedAssignment = deliveryAssignmentRepository.findById(assignment.getId()).orElseThrow();
        assertThat(completedAssignment.getStatus()).isEqualTo(AssignmentStatus.COMPLETED);

        // Parcel status MUST be DELIVERY_FAILED (retaining physical doorstep custody; RETURNED_TO_STORAGE requires reception re-intake)
        Parcel failedParcel = parcelRepository.findById(parcel.getId()).orElseThrow();
        assertThat(failedParcel.getStatus()).isEqualTo(ParcelStatus.DELIVERY_FAILED);
        assertThat(failedParcel.getDeliveredAt()).isNull();

        BookingParcel bp = bookingParcelRepository.findBySocietyIdAndBookingId(society.getId(), booking.getId()).get(0);
        assertThat(bp.getItemDeliveryStatus()).isEqualTo(ItemDeliveryStatus.REJECTED_BY_RESIDENT);
        assertThat(bp.getActiveParcelId()).isNull();

        // 5. Verify ParcelHistory records in MySQL
        List<ParcelHistory> history = parcelHistoryRepository.findBySocietyIdAndParcelIdOrderByCreatedAtAsc(society.getId(), parcel.getId());
        assertThat(history).hasSize(2);

        ParcelHistory h1 = history.get(0);
        assertThat(h1.getFromStatus()).isEqualTo(ParcelStatus.SCHEDULED_FOR_DELIVERY);
        assertThat(h1.getToStatus()).isEqualTo(ParcelStatus.OUT_FOR_DELIVERY);
        assertThat(h1.getActor().getId()).isEqualTo(reception.getId());
        assertThat(h1.getActorRole()).isEqualTo(UserRole.RECEPTION);

        ParcelHistory h2 = history.get(1);
        assertThat(h2.getFromStatus()).isEqualTo(ParcelStatus.OUT_FOR_DELIVERY);
        assertThat(h2.getToStatus()).isEqualTo(ParcelStatus.DELIVERY_FAILED);
        assertThat(h2.getActor().getId()).isEqualTo(runner.getId());
        assertThat(h2.getActorRole()).isEqualTo(UserRole.RUNNER);
    }

    @Test
    @DisplayName("MySQL Concurrency: Pessimistic write lock serializes concurrent runner assignments")
    void shouldPreventConcurrentAssignmentsFromCreatingMultipleActiveAssignmentsOnMySql() throws Exception {
        Society society = societyRepository.save(new Society("Concurrency Towers", "CT-01", "Koramangala", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Tower B", 8));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "202", 2));
        User resident = userRepository.save(new User(society, unit, "+919876540011", "res2@ct.com", "hash", "Resident", UserRole.RESIDENT));
        User reception = userRepository.save(new User(society, null, "+919876540012", "rec2@ct.com", "hash", "Staff", UserRole.RECEPTION));
        User runner1 = userRepository.save(new User(society, null, "+919876540013", "run1@ct.com", "hash", "Runner 1", UserRole.RUNNER));
        User runner2 = userRepository.save(new User(society, null, "+919876540014", "run2@ct.com", "hash", "Runner 2", UserRole.RUNNER));

        Parcel parcel = parcelRepository.save(new Parcel(society, unit, resident, "TRK-CT-55", "Delhivery"));
        parcel.setStatus(ParcelStatus.SCHEDULED_FOR_DELIVERY);
        parcel = parcelRepository.save(parcel);

        DeliverySlot slot = deliverySlotRepository.save(new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(14, 0), LocalTime.of(16, 0), 2));
        DeliveryBooking booking = deliveryBookingRepository.save(new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        ));
        bookingParcelRepository.save(new BookingParcel(booking, parcel, society, unit));

        // Concurrently invoke assignRunner from 2 threads
        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.CountDownLatch startLatch = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.Future<DeliveryAssignment> f1 = executor.submit(() -> {
            startLatch.await();
            return runnerAssignmentService.assignRunner(new RunnerAssignmentCommand(
                    society.getId(), booking.getId(), runner1.getId(), reception.getId()));
        });
        java.util.concurrent.Future<DeliveryAssignment> f2 = executor.submit(() -> {
            startLatch.await();
            return runnerAssignmentService.assignRunner(new RunnerAssignmentCommand(
                    society.getId(), booking.getId(), runner2.getId(), reception.getId()));
        });

        startLatch.countDown();
        DeliveryAssignment a1 = f1.get(5, java.util.concurrent.TimeUnit.SECONDS);
        DeliveryAssignment a2 = f2.get(5, java.util.concurrent.TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(a1).isNotNull();
        assertThat(a2).isNotNull();

        // One must be ASSIGNED, one must be REASSIGNED; active count in MySQL MUST be exactly 1
        Optional<DeliveryAssignment> activeAssignment = deliveryAssignmentRepository.findBySocietyIdAndBookingIdAndStatusIn(
                society.getId(), booking.getId(), List.of(AssignmentStatus.ASSIGNED));
        assertThat(activeAssignment).isPresent();

        List<DeliveryAssignment> allAssignments = deliveryAssignmentRepository.findBySocietyIdAndBookingIdOrderByAssignedAtDesc(
                society.getId(), booking.getId());
        assertThat(allAssignments).hasSize(2);
        assertThat(allAssignments).extracting(DeliveryAssignment::getStatus)
                .containsExactlyInAnyOrder(AssignmentStatus.ASSIGNED, AssignmentStatus.REASSIGNED);
    }

    @Test
    @DisplayName("MySQL Transaction Rollback: Attempt failure leaves database in pristine pre-attempt state")
    void shouldRollbackEntireOperationWhenAttemptFails() {
        Society society = societyRepository.save(new Society("Rollback Hills", "RH-01", "Harlur Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Block A", 4));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "102", 1));
        User resident = userRepository.save(new User(society, unit, "+919876540021", "res3@rh.com", "hash", "Resident", UserRole.RESIDENT));
        User reception = userRepository.save(new User(society, null, "+919876540022", "rec3@rh.com", "hash", "Staff", UserRole.RECEPTION));
        User runner = userRepository.save(new User(society, null, "+919876540023", "run3@rh.com", "hash", "Runner", UserRole.RUNNER));

        Parcel parcel = parcelRepository.save(new Parcel(society, unit, resident, "TRK-RH-01", "Ekart"));
        parcel.setStatus(ParcelStatus.SCHEDULED_FOR_DELIVERY);
        parcel = parcelRepository.save(parcel);

        DeliverySlot slot = deliverySlotRepository.save(new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 2));
        DeliveryBooking booking = deliveryBookingRepository.save(new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc",
                "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd"
        ));
        bookingParcelRepository.save(new BookingParcel(booking, parcel, society, unit));

        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(
                new RunnerAssignmentCommand(society.getId(), booking.getId(), runner.getId(), reception.getId()));

        int initialAttempts = jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_attempts", Integer.class);
        int initialHistory = jdbcTemplate.queryForObject("SELECT count(*) FROM parcel_history", Integer.class);

        // Attempt with unverified SUCCESSFUL_HANDOVER (triggers anti-bypass exception inside transaction)
        DeliveryAttemptRecordCommand bypassCmd = new DeliveryAttemptRecordCommand(
                society.getId(),
                assignment.getId(),
                booking.getId(),
                runner.getId(),
                AttemptStatus.SUCCESSFUL_HANDOVER,
                "Bypass attempt that rolls back",
                List.of(new ParcelOutcomeItem(parcel.getId(), ItemDeliveryStatus.DELIVERED, null))
        );

        assertThatThrownBy(() -> deliveryAttemptService.recordDeliveryAttempt(bypassCmd))
                .isInstanceOf(com.nexdrop.domain.delivery.exception.InvalidDeliveryAttemptException.class);

        int postAttempts = jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_attempts", Integer.class);
        int postHistory = jdbcTemplate.queryForObject("SELECT count(*) FROM parcel_history", Integer.class);

        assertThat(postAttempts).isEqualTo(initialAttempts);
        assertThat(postHistory).isEqualTo(initialHistory);

        DeliveryBooking preservedBooking = deliveryBookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(preservedBooking.getStatus()).isEqualTo(BookingStatus.DISPATCHED);

        Parcel preservedParcel = parcelRepository.findById(parcel.getId()).orElseThrow();
        assertThat(preservedParcel.getStatus()).isEqualTo(ParcelStatus.OUT_FOR_DELIVERY);

        DeliveryAssignment preservedAssignment = deliveryAssignmentRepository.findById(assignment.getId()).orElseThrow();
        assertThat(preservedAssignment.getStatus()).isEqualTo(AssignmentStatus.ASSIGNED);
    }
}
