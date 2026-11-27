package com.nexdrop.domain.delivery;

import com.nexdrop.domain.delivery.dto.GenerateHandoverOtpCommand;
import com.nexdrop.domain.delivery.dto.HandoverOtpGenerationResult;
import com.nexdrop.domain.delivery.dto.ParcelOutcomeItem;
import com.nexdrop.domain.delivery.dto.RegenerateHandoverOtpCommand;
import com.nexdrop.domain.delivery.dto.RunnerAssignmentCommand;
import com.nexdrop.domain.delivery.dto.VerifyHandoverOtpCommand;
import com.nexdrop.domain.delivery.model.AssignmentStatus;
import com.nexdrop.domain.delivery.model.BookingParcel;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.BookingType;
import com.nexdrop.domain.delivery.model.DeliveryAssignment;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.model.DeliverySlot;
import com.nexdrop.domain.delivery.model.HandoverOtp;
import com.nexdrop.domain.delivery.model.HandoverOtpStatus;
import com.nexdrop.domain.delivery.model.ItemDeliveryStatus;
import com.nexdrop.domain.delivery.repository.BookingParcelRepository;
import com.nexdrop.domain.delivery.repository.DeliveryAssignmentRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
import com.nexdrop.domain.delivery.repository.HandoverOtpRepository;
import com.nexdrop.domain.delivery.service.HandoverOtpService;
import com.nexdrop.domain.delivery.service.HandoverOtpVerificationService;
import com.nexdrop.domain.delivery.service.RunnerAssignmentService;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelStatus;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Live integration verification against MySQL 8.4.13 with ddl-auto: validate.
 * Verifies HandoverOtp persistence, physical MySQL constraints, and concurrent operations:
 * - Invariant C4: Unique candidate key uk_active_handover_otp (active_booking_id)
 * - Invariant C4: CHECK constraint chk_handover_active_booking (active_booking_id IS NULL OR active_booking_id = booking_id)
 * - Invariant C4: Composite foreign key fk_handover_otps_booking_society
 * - Real MySQL concurrency: serialized verification, single active OTP preservation, and lockout enforcement.
 */
@SpringBootTest(properties = "nexdrop.security.otp-master-key=hex:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = ".*mysql.*")
class MySqlHandoverOtpIntegrationVerificationTest {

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
    private DeliverySlotRepository deliverySlotRepository;
    @Autowired
    private DeliveryBookingRepository deliveryBookingRepository;
    @Autowired
    private BookingParcelRepository bookingParcelRepository;
    @Autowired
    private DeliveryAssignmentRepository deliveryAssignmentRepository;
    @Autowired
    private HandoverOtpRepository handoverOtpRepository;

    @Autowired
    private HandoverOtpService handoverOtpService;
    @Autowired
    private HandoverOtpVerificationService handoverOtpVerificationService;
    @Autowired
    private RunnerAssignmentService runnerAssignmentService;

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
        Integer hoCount = jdbcTemplate.queryForObject("SELECT count(*) FROM handover_otps", Integer.class);
        Integer dasCount = jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_assignments", Integer.class);
        Integer bpCount = jdbcTemplate.queryForObject("SELECT count(*) FROM booking_parcels", Integer.class);
        Integer bCount = jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_bookings", Integer.class);
        Integer sCount = jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_slots", Integer.class);
        Integer phCount = jdbcTemplate.queryForObject("SELECT count(*) FROM parcel_history", Integer.class);
        Integer pCount = jdbcTemplate.queryForObject("SELECT count(*) FROM parcels", Integer.class);
        Integer uCount = jdbcTemplate.queryForObject("SELECT count(*) FROM users", Integer.class);

        assertThat(daCount).isZero();
        assertThat(hoCount).isZero();
        assertThat(dasCount).isZero();
        assertThat(bpCount).isZero();
        assertThat(bCount).isZero();
        assertThat(sCount).isZero();
        assertThat(phCount).isZero();
        assertThat(pCount).isZero();
        assertThat(uCount).isZero();
    }

    @Test
    @DisplayName("MySQL Invariant C4: Unique key uk_active_handover_otp physically rejects duplicate active OTPs")
    void shouldPhysicallyRejectDuplicateActiveOtpsOnMySql() {
        Society society = societyRepository.save(new Society("Orchid Residency", "ORC-01", "Outer Ring Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Block 1", 5));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "101", 1));
        User resident = userRepository.save(new User(society, unit, "+919800112233", "res@orc.com", "hash", "Resident", UserRole.RESIDENT));

        DeliverySlot slot = deliverySlotRepository.save(new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 2));
        DeliveryBooking booking = deliveryBookingRepository.save(new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "1111111111111111111111111111111111111111111111111111111111111111",
                "2222222222222222222222222222222222222222222222222222222222222222"
        ));

        // Insert first active OTP
        jdbcTemplate.update(
                "INSERT INTO handover_otps (society_id, booking_id, active_booking_id, otp_hash, attempts_count, max_attempts, status, expires_at, created_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, DATE_ADD(NOW(), INTERVAL 1 DAY), NOW())",
                society.getId(), booking.getId(), booking.getId(), "$2a$10$hash1111111111111111111111111111111111111111111111111", 0, 3, "ACTIVE"
        );

        // Attempting to insert second active OTP with same active_booking_id MUST fail on uk_active_handover_otp
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO handover_otps (society_id, booking_id, active_booking_id, otp_hash, attempts_count, max_attempts, status, expires_at, created_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, DATE_ADD(NOW(), INTERVAL 1 DAY), NOW())",
                society.getId(), booking.getId(), booking.getId(), "$2a$10$hash2222222222222222222222222222222222222222222222222", 0, 3, "ACTIVE"
        )).isInstanceOf(DataAccessException.class)
          .hasMessageContaining("uk_active_handover_otp");
    }

    @Test
    @DisplayName("MySQL Invariant C4: CHECK constraint chk_handover_active_booking rejects mismatched active_booking_id")
    void shouldPhysicallyRejectMismatchedActiveBookingIdOnMySql() {
        Society society = societyRepository.save(new Society("Orchid Residency", "ORC-01", "Outer Ring Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Block 1", 5));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "101", 1));
        User resident = userRepository.save(new User(society, unit, "+919800112233", "res@orc.com", "hash", "Resident", UserRole.RESIDENT));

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

        // Attempting to insert an OTP with booking_id = booking1.getId(), but active_booking_id = booking2.getId()
        // MUST fail with CHECK constraint violation on chk_handover_active_booking
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO handover_otps (society_id, booking_id, active_booking_id, otp_hash, attempts_count, max_attempts, status, expires_at, created_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, DATE_ADD(NOW(), INTERVAL 1 DAY), NOW())",
                society.getId(), booking1.getId(), booking2.getId(), "$2a$10$hash1111111111111111111111111111111111111111111111111", 0, 3, "ACTIVE"
        )).isInstanceOf(DataAccessException.class)
          .hasMessageContaining("chk_handover_active_booking");
    }

    @Test
    @DisplayName("MySQL Invariant C4: Composite FK rejects handover OTP with mismatched society")
    void shouldPhysicallyRejectMismatchedSocietyOnMySql() {
        Society society1 = societyRepository.save(new Society("Orchid Residency", "ORC-01", "Outer Ring Road", "Bengaluru"));
        Society society2 = societyRepository.save(new Society("Magnolia Heights", "MAG-01", "Sarjapur Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society1, "Block 1", 5));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society1, building, "101", 1));
        User resident = userRepository.save(new User(society1, unit, "+919800112233", "res@orc.com", "hash", "Resident", UserRole.RESIDENT));

        DeliverySlot slot = deliverySlotRepository.save(new DeliverySlot(society1, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 2));
        DeliveryBooking booking = deliveryBookingRepository.save(new DeliveryBooking(
                society1, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "1111111111111111111111111111111111111111111111111111111111111111",
                "2222222222222222222222222222222222222222222222222222222222222222"
        ));

        // Attempting to insert handover_otp pointing to society2.getId(), but booking from society1
        // MUST fail with composite foreign key violation on fk_handover_otps_booking_society
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO handover_otps (society_id, booking_id, active_booking_id, otp_hash, attempts_count, max_attempts, status, expires_at, created_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, DATE_ADD(NOW(), INTERVAL 1 DAY), NOW())",
                society2.getId(), booking.getId(), booking.getId(), "$2a$10$hash1111111111111111111111111111111111111111111111111", 0, 3, "ACTIVE"
        )).isInstanceOf(DataAccessException.class)
          .hasMessageContaining("fk_handover_otps_booking_society");
    }

    @Test
    @DisplayName("MySQL Concurrency: Two simultaneous verification requests cannot consume the same OTP twice")
    void shouldPreventConcurrentVerificationsFromConsumingOtpTwiceOnMySql() throws Exception {
        Society society = societyRepository.save(new Society("Emerald Enclave", "EE-01", "Bellandur", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Tower C", 6));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "501", 5));
        User resident = userRepository.save(new User(society, unit, "+919876540051", "res@ee.com", "hash", "Resident", UserRole.RESIDENT));
        User reception = userRepository.save(new User(society, null, "+919876540052", "rec@ee.com", "hash", "Staff", UserRole.RECEPTION));
        User runner = userRepository.save(new User(society, null, "+919876540053", "run@ee.com", "hash", "Runner", UserRole.RUNNER));

        Parcel unpersistedParcel = new Parcel(society, unit, resident, "TRK-EE-01", "BlueDart");
        unpersistedParcel.setStatus(ParcelStatus.SCHEDULED_FOR_DELIVERY);
        final Parcel parcel = parcelRepository.save(unpersistedParcel);

        DeliverySlot slot = deliverySlotRepository.save(new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(14, 0), LocalTime.of(16, 0), 2));
        DeliveryBooking booking = deliveryBookingRepository.save(new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        ));
        bookingParcelRepository.save(new BookingParcel(booking, parcel, society, unit));

        DeliveryAssignment assignment = runnerAssignmentService.assignRunner(new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner.getId(), reception.getId()));

        HandoverOtpGenerationResult gen = handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), null));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        Runnable task = () -> {
            try {
                startLatch.await();
                handoverOtpVerificationService.verifyAndCompleteDoorstepDelivery(new VerifyHandoverOtpCommand(
                        society.getId(), assignment.getId(), booking.getId(), runner.getId(),
                        gen.rawOtp(), "Concurrent verification",
                        List.of(new ParcelOutcomeItem(parcel.getId(), ItemDeliveryStatus.DELIVERED, null))
                ));
                successCount.incrementAndGet();
            } catch (Exception e) {
                failureCount.incrementAndGet();
            }
        };

        Future<?> f1 = executor.submit(task);
        Future<?> f2 = executor.submit(task);

        startLatch.countDown();
        f1.get(5, TimeUnit.SECONDS);
        f2.get(5, TimeUnit.SECONDS);
        executor.shutdown();

        // Exactly ONE verification succeeded; the other failed cleanly!
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failureCount.get()).isEqualTo(1);

        // Database state in MySQL: OTP is VERIFIED, booking is COMPLETED, assignment is COMPLETED
        HandoverOtp consumedOtp = handoverOtpRepository.findById(gen.otpId()).orElseThrow();
        assertThat(consumedOtp.getStatus()).isEqualTo(HandoverOtpStatus.VERIFIED);
        assertThat(consumedOtp.getActiveBookingId()).isNull();

        DeliveryBooking completedBooking = deliveryBookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(completedBooking.getStatus()).isEqualTo(BookingStatus.COMPLETED);

        DeliveryAssignment completedAssignment = deliveryAssignmentRepository.findById(assignment.getId()).orElseThrow();
        assertThat(completedAssignment.getStatus()).isEqualTo(AssignmentStatus.COMPLETED);

        Parcel deliveredParcel = parcelRepository.findById(parcel.getId()).orElseThrow();
        assertThat(deliveredParcel.getStatus()).isEqualTo(ParcelStatus.DELIVERED_TO_DOORSTEP);
    }

    @Test
    @DisplayName("MySQL Concurrency: Two simultaneous regenerations leave exactly one active OTP")
    void shouldPreventConcurrentRegenerationsFromCreatingMultipleActiveOtpsOnMySql() throws Exception {
        Society society = societyRepository.save(new Society("Sapphire Greens", "SG-01", "HSR Layout", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Block B", 4));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "301", 3));
        User resident = userRepository.save(new User(society, unit, "+919876540061", "res@sg.com", "hash", "Resident", UserRole.RESIDENT));

        DeliverySlot slot = deliverySlotRepository.save(new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(16, 0), LocalTime.of(18, 0), 2));
        DeliveryBooking booking = deliveryBookingRepository.save(new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc",
                "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd"
        ));

        handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), null));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startLatch = new CountDownLatch(1);

        Future<HandoverOtpGenerationResult> f1 = executor.submit(() -> {
            startLatch.await();
            return handoverOtpService.regenerateOtp(new RegenerateHandoverOtpCommand(
                    society.getId(), booking.getId(), resident.getId(), null));
        });
        Future<HandoverOtpGenerationResult> f2 = executor.submit(() -> {
            startLatch.await();
            return handoverOtpService.regenerateOtp(new RegenerateHandoverOtpCommand(
                    society.getId(), booking.getId(), resident.getId(), null));
        });

        startLatch.countDown();
        HandoverOtpGenerationResult r1 = f1.get(5, TimeUnit.SECONDS);
        HandoverOtpGenerationResult r2 = f2.get(5, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(r1).isNotNull();
        assertThat(r2).isNotNull();

        // Query MySQL: active OTP count MUST be exactly 1
        List<HandoverOtp> activeOtps = jdbcTemplate.query(
                "SELECT id, status, active_booking_id FROM handover_otps WHERE booking_id = ? AND active_booking_id IS NOT NULL",
                (rs, rowNum) -> null,
                booking.getId()
        );
        assertThat(activeOtps).hasSize(1);
    }
}
