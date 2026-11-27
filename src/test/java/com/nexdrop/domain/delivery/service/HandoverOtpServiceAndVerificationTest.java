package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.dto.GenerateHandoverOtpCommand;
import com.nexdrop.domain.delivery.dto.HandoverOtpGenerationResult;
import com.nexdrop.domain.delivery.dto.HandoverVerificationResult;
import com.nexdrop.domain.delivery.dto.ParcelOutcomeItem;
import com.nexdrop.domain.delivery.dto.RegenerateHandoverOtpCommand;
import com.nexdrop.domain.delivery.dto.RunnerAssignmentCommand;
import com.nexdrop.domain.delivery.dto.VerifyHandoverOtpCommand;
import com.nexdrop.domain.delivery.exception.HandoverOtpExpiredException;
import com.nexdrop.domain.delivery.exception.HandoverOtpLockedException;
import com.nexdrop.domain.delivery.exception.InvalidDeliveryAttemptException;
import com.nexdrop.domain.delivery.exception.InvalidHandoverOtpException;
import com.nexdrop.domain.delivery.model.AssignmentStatus;
import com.nexdrop.domain.delivery.model.AttemptStatus;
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
import com.nexdrop.domain.delivery.repository.DeliveryAttemptRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
import com.nexdrop.domain.delivery.repository.HandoverOtpRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Handover OTP Service & Verification Integration Tests")
class HandoverOtpServiceAndVerificationTest {

    @Autowired
    private SocietyRepository societyRepository;
    @Autowired
    private BuildingRepository buildingRepository;
    @Autowired
    private ApartmentUnitRepository apartmentUnitRepository;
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
    private HandoverOtpRepository handoverOtpRepository;

    @Autowired
    private HandoverOtpService handoverOtpService;
    @Autowired
    private HandoverOtpVerificationService handoverOtpVerificationService;
    @Autowired
    private RunnerAssignmentService runnerAssignmentService;
    @Autowired
    private DeliveryAttemptService deliveryAttemptService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Society society;
    private ApartmentUnit unit;
    private User resident;
    private User runner;
    private User receptionSupervisor;
    private DeliveryBooking booking;
    private Parcel parcel1;
    private Parcel parcel2;
    private DeliveryAssignment assignment;

    @BeforeEach
    void setUp() {
        cleanDatabase();

        society = societyRepository.save(new Society("Green Oaks", "GO-01", "Koramangala", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Tower Alpha", 8));
        unit = apartmentUnitRepository.save(new ApartmentUnit(society, building, "402", 4));
        resident = userRepository.save(new User(society, unit, "+919876540001", "resident@go.com", "hash", "Resident", UserRole.RESIDENT));
        runner = userRepository.save(new User(society, null, "+919876540002", "runner@go.com", "hash", "Runner", UserRole.RUNNER));
        receptionSupervisor = userRepository.save(new User(society, null, "+919876540003", "reception@go.com", "hash", "Supervisor", UserRole.RECEPTION));

        parcel1 = parcelRepository.save(new Parcel(society, unit, resident, "TRK-OTP-1", "Amazon"));
        parcel1.setStatus(ParcelStatus.SCHEDULED_FOR_DELIVERY);
        parcel1 = parcelRepository.save(parcel1);

        parcel2 = parcelRepository.save(new Parcel(society, unit, resident, "TRK-OTP-2", "Flipkart"));
        parcel2.setStatus(ParcelStatus.SCHEDULED_FOR_DELIVERY);
        parcel2 = parcelRepository.save(parcel2);

        DeliverySlot slot = deliverySlotRepository.save(new DeliverySlot(
                society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 2));

        DeliveryBooking unpersistedBooking = new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "1111111111111111111111111111111111111111111111111111111111111111",
                "2222222222222222222222222222222222222222222222222222222222222222"
        );
        unpersistedBooking.setDeliveryNotes("Flat 402");
        booking = deliveryBookingRepository.save(unpersistedBooking);

        bookingParcelRepository.save(new BookingParcel(booking, parcel1, society, unit));
        bookingParcelRepository.save(new BookingParcel(booking, parcel2, society, unit));

        // Assign runner and dispatch booking
        assignment = runnerAssignmentService.assignRunner(new RunnerAssignmentCommand(
                society.getId(), booking.getId(), runner.getId(), receptionSupervisor.getId()));
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM delivery_attempts");
        jdbcTemplate.update("DELETE FROM handover_otps");
        jdbcTemplate.update("DELETE FROM delivery_assignments");
        jdbcTemplate.update("DELETE FROM booking_parcels");
        jdbcTemplate.update("DELETE FROM delivery_bookings");
        jdbcTemplate.update("DELETE FROM delivery_slots");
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
    }

    @Test
    @DisplayName("Generation: Generates initial Handover OTP with BCrypt hash and single active pointer")
    void shouldGenerateInitialHandoverOtpSuccessfully() {
        GenerateHandoverOtpCommand cmd = new GenerateHandoverOtpCommand(
                society.getId(), booking.getId(), resident.getId(), null);

        HandoverOtpGenerationResult result = handoverOtpService.generateInitialOtp(cmd);

        assertThat(result.otpId()).isNotNull();
        assertThat(result.rawOtp()).hasSize(6);

        HandoverOtp persisted = handoverOtpRepository.findById(result.otpId()).orElseThrow();
        assertThat(persisted.getActiveBookingId()).isEqualTo(booking.getId());
        assertThat(persisted.getStatus()).isEqualTo(HandoverOtpStatus.ACTIVE);
        assertThat(persisted.getAttemptsCount()).isZero();
        assertThat(persisted.getMaxAttempts()).isEqualTo(3);

        // Plaintext OTP is NEVER stored; stored value is a valid BCrypt hash
        assertThat(persisted.getOtpHash()).isNotEqualTo(result.rawOtp());
        assertThat(passwordEncoder.matches(result.rawOtp(), persisted.getOtpHash())).isTrue();
    }

    @Test
    @DisplayName("MVP Rule A: Slot in future sets OTP expiry to scheduled slot end time")
    void shouldSetExpiryToSlotEndTimeWhenSlotIsInFuture() {
        GenerateHandoverOtpCommand cmd = new GenerateHandoverOtpCommand(
                society.getId(), booking.getId(), resident.getId(), null);

        HandoverOtpGenerationResult result = handoverOtpService.generateInitialOtp(cmd);

        LocalDateTime expectedSlotEnd = LocalDateTime.of(booking.getSlot().getSlotDate(), booking.getSlot().getEndTime());
        assertThat(result.expiresAt()).isEqualTo(expectedSlotEnd);

        HandoverOtp persisted = handoverOtpRepository.findById(result.otpId()).orElseThrow();
        assertThat(persisted.getExpiresAt()).isEqualTo(expectedSlotEnd);
    }

    @Test
    @DisplayName("MVP Rule B: Slot already ended sets OTP expiry to generation time + 2 hours grace period")
    void shouldSetExpiryToTwoHoursGraceWhenSlotIsInPast() {
        DeliverySlot pastSlot = deliverySlotRepository.save(new DeliverySlot(
                society, LocalDate.now().minusDays(1), LocalTime.of(18, 0), LocalTime.of(20, 0), 2));

        DeliveryBooking pastBooking = deliveryBookingRepository.save(new DeliveryBooking(
                society, pastSlot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "3333333333333333333333333333333333333333333333333333333333333333",
                "4444444444444444444444444444444444444444444444444444444444444444"
        ));

        LocalDateTime beforeGen = LocalDateTime.now();
        HandoverOtpGenerationResult result = handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), pastBooking.getId(), resident.getId(), null));
        LocalDateTime afterGen = LocalDateTime.now();

        assertThat(result.expiresAt()).isAfterOrEqualTo(beforeGen.plusHours(2));
        assertThat(result.expiresAt()).isBeforeOrEqualTo(afterGen.plusHours(2));
    }

    @Test
    @DisplayName("MVP Rule B Edge: Slot ending at or before current time sets OTP expiry to now + 2 hours grace")
    void shouldSetExpiryToTwoHoursGraceWhenSlotEndsAtOrBeforeNow() {
        DeliverySlot todayPastSlot = deliverySlotRepository.save(new DeliverySlot(
                society, LocalDate.now(), LocalTime.MIN, LocalTime.MIN.plusMinutes(1), 2));

        DeliveryBooking todayPastBooking = deliveryBookingRepository.save(new DeliveryBooking(
                society, todayPastSlot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "5555555555555555555555555555555555555555555555555555555555555555",
                "6666666666666666666666666666666666666666666666666666666666666666"
        ));

        LocalDateTime beforeGen = LocalDateTime.now();
        HandoverOtpGenerationResult result = handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), todayPastBooking.getId(), resident.getId(), null));
        LocalDateTime afterGen = LocalDateTime.now();

        assertThat(result.expiresAt()).isAfterOrEqualTo(beforeGen.plusHours(2));
        assertThat(result.expiresAt()).isBeforeOrEqualTo(afterGen.plusHours(2));
    }

    @Test
    @DisplayName("MVP Rule C: Missing slot sets OTP expiry to generation time + 24 hours")
    void shouldSetExpiryToTwentyFourHoursWhenBookingHasNoSlot() {
        DeliveryBooking slotlessBooking = deliveryBookingRepository.save(new DeliveryBooking(
                society, null, unit, resident, BookingType.SELF_PICKUP,
                "7777777777777777777777777777777777777777777777777777777777777777",
                "8888888888888888888888888888888888888888888888888888888888888888"
        ));

        LocalDateTime beforeGen = LocalDateTime.now();
        HandoverOtpGenerationResult result = handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), slotlessBooking.getId(), resident.getId(), null));
        LocalDateTime afterGen = LocalDateTime.now();

        assertThat(result.expiresAt()).isAfterOrEqualTo(beforeGen.plusHours(24));
        assertThat(result.expiresAt()).isBeforeOrEqualTo(afterGen.plusHours(24));
    }

    @Test
    @DisplayName("MVP Rule D: Explicit requested expiry is preserved exactly")
    void shouldPreserveExplicitRequestedExpiry() {
        LocalDateTime requested = LocalDateTime.now().plusMinutes(45);
        HandoverOtpGenerationResult result = handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), requested));

        assertThat(result.expiresAt()).isEqualTo(requested);

        HandoverOtp persisted = handoverOtpRepository.findById(result.otpId()).orElseThrow();
        assertThat(persisted.getExpiresAt()).isEqualTo(requested);
    }

    @Test
    @DisplayName("Terminal Status Guard: Generating or regenerating OTP on CANCELLED or COMPLETED booking is rejected")
    void shouldRejectOtpOperationsOnTerminalBookings() {
        booking.setStatus(BookingStatus.CANCELLED);
        deliveryBookingRepository.save(booking);

        assertThatThrownBy(() -> handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), null)))
                .isInstanceOf(InvalidHandoverOtpException.class)
                .hasMessageContaining("terminal status");

        assertThatThrownBy(() -> handoverOtpService.regenerateOtp(
                new RegenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), null)))
                .isInstanceOf(InvalidHandoverOtpException.class)
                .hasMessageContaining("terminal status");

        booking.setStatus(BookingStatus.COMPLETED);
        deliveryBookingRepository.save(booking);

        assertThatThrownBy(() -> handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), null)))
                .isInstanceOf(InvalidHandoverOtpException.class)
                .hasMessageContaining("terminal status");
    }

    @Test
    @DisplayName("Regeneration: Resident can regenerate active OTP; old OTP is superseded")
    void shouldAllowResidentToRegenerateActiveOtpAndSupersedeOld() {
        HandoverOtpGenerationResult initial = handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), null));

        RegenerateHandoverOtpCommand regenCmd = new RegenerateHandoverOtpCommand(
                society.getId(), booking.getId(), resident.getId(), null);

        HandoverOtpGenerationResult regen = handoverOtpService.regenerateOtp(regenCmd);

        assertThat(regen.otpId()).isNotEqualTo(initial.otpId());
        assertThat(regen.rawOtp()).hasSize(6);

        // Old OTP is SUPERSEDED and deactivated
        HandoverOtp oldOtp = handoverOtpRepository.findById(initial.otpId()).orElseThrow();
        assertThat(oldOtp.getStatus()).isEqualTo(HandoverOtpStatus.SUPERSEDED);
        assertThat(oldOtp.getActiveBookingId()).isNull();

        // New OTP is ACTIVE
        HandoverOtp newOtp = handoverOtpRepository.findById(regen.otpId()).orElseThrow();
        assertThat(newOtp.getStatus()).isEqualTo(HandoverOtpStatus.ACTIVE);
        assertThat(newOtp.getActiveBookingId()).isEqualTo(booking.getId());
    }

    @Test
    @DisplayName("Anti-Bypass: Resident CANNOT regenerate a LOCKED OTP; supervisor override required")
    void shouldRejectResidentRegenerationOfLockedOtp() {
        HandoverOtpGenerationResult gen = handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), null));

        // Lock the OTP
        HandoverOtp otp = handoverOtpRepository.findById(gen.otpId()).orElseThrow();
        otp.incrementAttempts();
        otp.incrementAttempts();
        otp.incrementAttempts();
        otp.lock();
        handoverOtpRepository.save(otp);

        // Resident self-service regeneration MUST be rejected
        RegenerateHandoverOtpCommand residentCmd = new RegenerateHandoverOtpCommand(
                society.getId(), booking.getId(), resident.getId(), null);

        assertThatThrownBy(() -> handoverOtpService.regenerateOtp(residentCmd))
                .isInstanceOf(InvalidHandoverOtpException.class)
                .hasMessageContaining("Supervisor override");

        // Supervisor (RECEPTION or ADMIN) CAN regenerate and reset the lockout
        RegenerateHandoverOtpCommand supervisorCmd = new RegenerateHandoverOtpCommand(
                society.getId(), booking.getId(), receptionSupervisor.getId(), null);

        HandoverOtpGenerationResult supervisorRegen = handoverOtpService.regenerateOtp(supervisorCmd);
        assertThat(supervisorRegen.otpId()).isNotNull();

        HandoverOtp freshOtp = handoverOtpRepository.findById(supervisorRegen.otpId()).orElseThrow();
        assertThat(freshOtp.getStatus()).isEqualTo(HandoverOtpStatus.ACTIVE);
        assertThat(freshOtp.getActiveBookingId()).isEqualTo(booking.getId());
    }

    @Test
    @DisplayName("Verification: Successful OTP completes delivery, updates parcels, booking, assignment, and history")
    void shouldVerifyOtpAndCompleteDeliverySuccessfully() {
        HandoverOtpGenerationResult gen = handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), null));

        VerifyHandoverOtpCommand verifyCmd = new VerifyHandoverOtpCommand(
                society.getId(),
                assignment.getId(),
                booking.getId(),
                runner.getId(),
                gen.rawOtp(),
                "Delivered to resident in person",
                List.of(
                        new ParcelOutcomeItem(parcel1.getId(), ItemDeliveryStatus.DELIVERED, null),
                        new ParcelOutcomeItem(parcel2.getId(), ItemDeliveryStatus.DELIVERED, null)
                )
        );

        HandoverVerificationResult result = handoverOtpVerificationService.verifyAndCompleteDoorstepDelivery(verifyCmd);

        assertThat(result.attemptStatus()).isEqualTo(AttemptStatus.SUCCESSFUL_HANDOVER);

        // OTP is consumed: VERIFIED and deactivated
        HandoverOtp consumedOtp = handoverOtpRepository.findById(gen.otpId()).orElseThrow();
        assertThat(consumedOtp.getStatus()).isEqualTo(HandoverOtpStatus.VERIFIED);
        assertThat(consumedOtp.getActiveBookingId()).isNull();
        assertThat(consumedOtp.getVerifiedByUser().getId()).isEqualTo(runner.getId());
        assertThat(consumedOtp.getVerifiedAt()).isNotNull();

        // Booking is COMPLETED
        DeliveryBooking completedBooking = deliveryBookingRepository.findById(booking.getId()).orElseThrow();
        assertThat(completedBooking.getStatus()).isEqualTo(BookingStatus.COMPLETED);
        assertThat(completedBooking.getCompletedAt()).isNotNull();

        // Assignment is COMPLETED
        DeliveryAssignment completedAssignment = deliveryAssignmentRepository.findById(assignment.getId()).orElseThrow();
        assertThat(completedAssignment.getStatus()).isEqualTo(AssignmentStatus.COMPLETED);

        // Parcels are DELIVERED_TO_DOORSTEP
        Parcel p1 = parcelRepository.findById(parcel1.getId()).orElseThrow();
        assertThat(p1.getStatus()).isEqualTo(ParcelStatus.DELIVERED_TO_DOORSTEP);
        assertThat(p1.getDeliveredAt()).isNotNull();

        Parcel p2 = parcelRepository.findById(parcel2.getId()).orElseThrow();
        assertThat(p2.getStatus()).isEqualTo(ParcelStatus.DELIVERED_TO_DOORSTEP);
        assertThat(p2.getDeliveredAt()).isNotNull();

        // BookingParcels deactivated
        List<BookingParcel> bps = bookingParcelRepository.findBySocietyIdAndBookingId(society.getId(), booking.getId());
        assertThat(bps).allMatch(bp -> bp.getItemDeliveryStatus() == ItemDeliveryStatus.DELIVERED && bp.getActiveParcelId() == null);

        // ParcelHistory records created with runner actor
        List<ParcelHistory> h1 = parcelHistoryRepository.findBySocietyIdAndParcelIdOrderByCreatedAtAsc(society.getId(), parcel1.getId());
        assertThat(h1).extracting(ParcelHistory::getToStatus)
                .contains(ParcelStatus.OUT_FOR_DELIVERY, ParcelStatus.DELIVERED_TO_DOORSTEP);
    }

    @Test
    @DisplayName("Verification: Incorrect OTP increments counter; 3rd failure locks OTP and logs INCORRECT_OTP_LIMIT")
    void shouldIncrementAttemptsAndLockAfterThreeFailures() {
        HandoverOtpGenerationResult gen = handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), null));

        VerifyHandoverOtpCommand failCmd1 = new VerifyHandoverOtpCommand(
                society.getId(), assignment.getId(), booking.getId(), runner.getId(), "000000", "Try 1", List.of());

        // Attempt 1 fails
        assertThatThrownBy(() -> handoverOtpVerificationService.verifyAndCompleteDoorstepDelivery(failCmd1))
                .isInstanceOf(InvalidHandoverOtpException.class)
                .hasMessageContaining("Attempt 1 of 3");

        HandoverOtp otp1 = handoverOtpRepository.findById(gen.otpId()).orElseThrow();
        assertThat(otp1.getAttemptsCount()).isEqualTo(1);
        assertThat(otp1.getStatus()).isEqualTo(HandoverOtpStatus.ACTIVE);
        assertThat(deliveryAttemptRepository.count()).isZero();

        // Attempt 2 fails
        VerifyHandoverOtpCommand failCmd2 = new VerifyHandoverOtpCommand(
                society.getId(), assignment.getId(), booking.getId(), runner.getId(), "111111", "Try 2", List.of());
        assertThatThrownBy(() -> handoverOtpVerificationService.verifyAndCompleteDoorstepDelivery(failCmd2))
                .isInstanceOf(InvalidHandoverOtpException.class)
                .hasMessageContaining("Attempt 2 of 3");

        HandoverOtp otp2 = handoverOtpRepository.findById(gen.otpId()).orElseThrow();
        assertThat(otp2.getAttemptsCount()).isEqualTo(2);
        assertThat(otp2.getStatus()).isEqualTo(HandoverOtpStatus.ACTIVE);
        assertThat(deliveryAttemptRepository.count()).isZero();

        // Attempt 3 fails: Lockout reached!
        VerifyHandoverOtpCommand failCmd3 = new VerifyHandoverOtpCommand(
                society.getId(), assignment.getId(), booking.getId(), runner.getId(), "222222", "Try 3", List.of());
        assertThatThrownBy(() -> handoverOtpVerificationService.verifyAndCompleteDoorstepDelivery(failCmd3))
                .isInstanceOf(HandoverOtpLockedException.class)
                .hasMessageContaining("3 failed attempts");

        HandoverOtp otp3 = handoverOtpRepository.findById(gen.otpId()).orElseThrow();
        assertThat(otp3.getAttemptsCount()).isEqualTo(3);
        assertThat(otp3.getStatus()).isEqualTo(HandoverOtpStatus.LOCKED);
        assertThat(otp3.getActiveBookingId()).isNull();

        // INCORRECT_OTP_LIMIT delivery attempt was persisted!
        List<com.nexdrop.domain.delivery.model.DeliveryAttempt> attempts = deliveryAttemptRepository.findAll();
        assertThat(attempts).hasSize(1);
        assertThat(attempts.get(0).getAttemptStatus()).isEqualTo(AttemptStatus.INCORRECT_OTP_LIMIT);

        // Booking remains DISPATCHED and parcels remain OUT_FOR_DELIVERY
        assertThat(deliveryBookingRepository.findById(booking.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.DISPATCHED);
        assertThat(parcelRepository.findById(parcel1.getId()).orElseThrow().getStatus())
                .isEqualTo(ParcelStatus.OUT_FOR_DELIVERY);

        // Further attempt is blocked as locked
        assertThatThrownBy(() -> handoverOtpVerificationService.verifyAndCompleteDoorstepDelivery(failCmd3))
                .isInstanceOf(HandoverOtpLockedException.class);
    }

    @Test
    @DisplayName("Verification: Expired OTP is rejected and marked EXPIRED")
    void shouldRejectExpiredOtp() {
        LocalDateTime pastExpiry = LocalDateTime.now().minusMinutes(10);
        HandoverOtpGenerationResult gen = handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), pastExpiry));

        VerifyHandoverOtpCommand verifyCmd = new VerifyHandoverOtpCommand(
                society.getId(), assignment.getId(), booking.getId(), runner.getId(), gen.rawOtp(), "Notes", List.of());

        assertThatThrownBy(() -> handoverOtpVerificationService.verifyAndCompleteDoorstepDelivery(verifyCmd))
                .isInstanceOf(HandoverOtpExpiredException.class)
                .hasMessageContaining("expired");

        HandoverOtp expiredOtp = handoverOtpRepository.findById(gen.otpId()).orElseThrow();
        assertThat(expiredOtp.getStatus()).isEqualTo(HandoverOtpStatus.EXPIRED);
        assertThat(expiredOtp.getActiveBookingId()).isNull();
    }

    @Test
    @DisplayName("Verification: Partial handover verifies OTP, delivers accepted parcel, and marks rejected parcel DELIVERY_FAILED")
    void shouldExecutePartialHandoverWithVerifiedOtp() {
        HandoverOtpGenerationResult gen = handoverOtpService.generateInitialOtp(
                new GenerateHandoverOtpCommand(society.getId(), booking.getId(), resident.getId(), null));

        VerifyHandoverOtpCommand partialCmd = new VerifyHandoverOtpCommand(
                society.getId(),
                assignment.getId(),
                booking.getId(),
                runner.getId(),
                gen.rawOtp(),
                "Parcel 2 damaged, resident refused it",
                List.of(
                        new ParcelOutcomeItem(parcel1.getId(), ItemDeliveryStatus.DELIVERED, null),
                        new ParcelOutcomeItem(parcel2.getId(), ItemDeliveryStatus.REJECTED_BY_RESIDENT, "Box crushed")
                )
        );

        HandoverVerificationResult result = handoverOtpVerificationService.verifyAndCompleteDoorstepDelivery(partialCmd);
        assertThat(result.attemptStatus()).isEqualTo(AttemptStatus.PARTIAL_HANDOVER);

        // Parcel 1 delivered
        Parcel p1 = parcelRepository.findById(parcel1.getId()).orElseThrow();
        assertThat(p1.getStatus()).isEqualTo(ParcelStatus.DELIVERED_TO_DOORSTEP);
        assertThat(p1.getDeliveredAt()).isNotNull();

        // Parcel 2 delivery failed (preserves runner physical doorstep custody)
        Parcel p2 = parcelRepository.findById(parcel2.getId()).orElseThrow();
        assertThat(p2.getStatus()).isEqualTo(ParcelStatus.DELIVERY_FAILED);
        assertThat(p2.getDeliveredAt()).isNull();

        // Booking status is FAILED (since delivery was incomplete)
        assertThat(deliveryBookingRepository.findById(booking.getId()).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.FAILED);
        assertThat(deliveryAssignmentRepository.findById(assignment.getId()).orElseThrow().getStatus())
                .isEqualTo(AssignmentStatus.COMPLETED);
    }

    @Test
    @DisplayName("Anti-Bypass Guard: Direct caller invocation of DeliveryAttemptService with completion statuses is blocked")
    void shouldPreventDirectCallerBypassOfHandoverOtpGuard() {
        // Attempting to directly record SUCCESSFUL_HANDOVER without OTP verification
        com.nexdrop.domain.delivery.dto.DeliveryAttemptRecordCommand bypassCmd =
                new com.nexdrop.domain.delivery.dto.DeliveryAttemptRecordCommand(
                        society.getId(),
                        assignment.getId(),
                        booking.getId(),
                        runner.getId(),
                        AttemptStatus.SUCCESSFUL_HANDOVER,
                        "Hacked direct completion",
                        List.of(new ParcelOutcomeItem(parcel1.getId(), ItemDeliveryStatus.DELIVERED, null))
                );

        assertThatThrownBy(() -> deliveryAttemptService.recordDeliveryAttempt(bypassCmd))
                .isInstanceOf(InvalidDeliveryAttemptException.class)
                .hasMessageContaining("HandoverOtpVerificationService");
    }
}
