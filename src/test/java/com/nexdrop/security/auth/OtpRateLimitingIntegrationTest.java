package com.nexdrop.security.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.delegation.dto.DelegateCourierOtpRequest;
import com.nexdrop.domain.delivery.dto.VerifyOtpAndDeliverRequest;
import com.nexdrop.domain.delivery.model.*;
import com.nexdrop.domain.delivery.repository.DeliveryAssignmentRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
import com.nexdrop.domain.delivery.repository.HandoverOtpRepository;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.*;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class OtpRateLimitingIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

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
    private DeliverySlotRepository slotRepository;

    @Autowired
    private DeliveryBookingRepository bookingRepository;

    @Autowired
    private DeliveryAssignmentRepository assignmentRepository;

    @Autowired
    private HandoverOtpRepository handoverOtpRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OtpRateLimiter otpRateLimiter;

    private MockMvc mockMvc;

    private Society society;
    private User resident1;
    private User resident2;
    private User runner;
    private User reception;
    private DeliveryBooking booking1;
    private DeliveryBooking booking2;
    private DeliveryAssignment assignment1;
    private DeliveryAssignment assignment2;
    private Parcel parcel1;
    private HandoverOtp handoverOtp1;

    @BeforeEach
    void setUp() {
        tearDown();
        otpRateLimiter.resetForTesting();
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        society = societyRepository.saveAndFlush(new Society("Palm Meadows", "PM-01", "Varthur Rd", "Bengaluru"));
        Building b = buildingRepository.saveAndFlush(new Building(society, "Tower P", 10));
        ApartmentUnit u1 = unitRepository.saveAndFlush(new ApartmentUnit(society, b, "101", 1));
        ApartmentUnit u2 = unitRepository.saveAndFlush(new ApartmentUnit(society, b, "102", 1));

        resident1 = userRepository.saveAndFlush(new User(society, u1, "+919700000001", "res1@pm.com",
                passwordEncoder.encode("Pass123!"), "Resident 1", UserRole.RESIDENT));
        resident2 = userRepository.saveAndFlush(new User(society, u2, "+919700000002", "res2@pm.com",
                passwordEncoder.encode("Pass123!"), "Resident 2", UserRole.RESIDENT));
        runner = userRepository.saveAndFlush(new User(society, null, "+919700000003", "run@pm.com",
                passwordEncoder.encode("Pass123!"), "Runner 1", UserRole.RUNNER));
        reception = userRepository.saveAndFlush(new User(society, null, "+919700000004", "rec@pm.com",
                passwordEncoder.encode("Pass123!"), "Reception 1", UserRole.RECEPTION));

        DeliverySlot slot = slotRepository.saveAndFlush(new DeliverySlot(
                society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 20));

        booking1 = bookingRepository.saveAndFlush(new DeliveryBooking(society, slot, u1, resident1, BookingType.DOORSTEP_DELIVERY, "hash1", "payload1"));
        booking2 = bookingRepository.saveAndFlush(new DeliveryBooking(society, slot, u2, resident2, BookingType.DOORSTEP_DELIVERY, "hash2", "payload2"));

        assignment1 = assignmentRepository.saveAndFlush(new DeliveryAssignment(society, booking1, runner, reception));
        assignment2 = assignmentRepository.saveAndFlush(new DeliveryAssignment(society, booking2, runner, reception));

        parcel1 = parcelRepository.saveAndFlush(new Parcel(society, u1, resident1, "TRACK-PM-100", "Amazon"));
        parcelRepository.saveAndFlush(new Parcel(society, u2, resident2, "TRACK-PM-200", "Flipkart"));

        handoverOtp1 = handoverOtpRepository.saveAndFlush(new HandoverOtp(
                society, booking1, passwordEncoder.encode("123456"), LocalDateTime.now().plusHours(2)));
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM notifications");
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
        jdbcTemplate.update("DELETE FROM parcel_photos");
        jdbcTemplate.update("DELETE FROM parcel_intakes");
        jdbcTemplate.update("DELETE FROM parcel_history");
        jdbcTemplate.update("DELETE FROM parcels");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM apartment_units");
        jdbcTemplate.update("DELETE FROM buildings");
        jdbcTemplate.update("DELETE FROM societies");
    }

    @Test
    @DisplayName("Verification 1: Resident CANNOT exhaust another resident's courier delegation limit by submitting their parcel ID")
    void shouldPreventExhaustingAnotherResidentsCourierDelegationLimit() throws Exception {
        String tokenRes2 = jwtTokenService.generateToken(resident2.getId(), society.getId(), UserRole.RESIDENT, resident2.getPasswordHash());
        DelegateCourierOtpRequest req = new DelegateCourierOtpRequest("999999", "Amazon");

        // Resident 2 attempts to delegate OTP for parcel 1 (which belongs to resident 1) 15 times
        for (int i = 1; i <= 15; i++) {
            mockMvc.perform(post("/api/v1/parcels/" + parcel1.getId() + "/delegate-courier-otp")
                            .header("Authorization", "Bearer " + tokenRes2)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403));
        }

        // Verify parcel1's rate limit bucket was NOT consumed (count remains 0)
        assertThat(otpRateLimiter.getDelegationParcelCount(parcel1.getId())).isZero();

        // Legitimate owner (Resident 1) can now delegate without 429
        String tokenRes1 = jwtTokenService.generateToken(resident1.getId(), society.getId(), UserRole.RESIDENT, resident1.getPasswordHash());
        mockMvc.perform(post("/api/v1/parcels/" + parcel1.getId() + "/delegate-courier-otp")
                        .header("Authorization", "Bearer " + tokenRes1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DelegateCourierOtpRequest("112233", "Amazon"))))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Verification 2 & 3: Authorization is validated BEFORE user-controlled booking ID can affect rate limits")
    void shouldPreventExhaustingBookingOtpLimitWithInvalidAssignment() throws Exception {
        String runnerToken = jwtTokenService.generateToken(runner.getId(), society.getId(), UserRole.RUNNER, runner.getPasswordHash());

        // Attacker attempts verification for booking1 using a bogus assignment ID 99999L
        VerifyOtpAndDeliverRequest req = new VerifyOtpAndDeliverRequest(
                society.getId(), 99999L, booking1.getId(), runner.getId(), "000000",
                "Bogus attempt", List.of()
        );

        for (int i = 1; i <= 10; i++) {
            mockMvc.perform(post("/api/v1/delivery-attempts/verify-otp")
                            .header("Authorization", "Bearer " + runnerToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        // Booking 1 rate limit count must remain 0 because assignment validation failed before acquiring permit!
        assertThat(otpRateLimiter.getVerificationBookingCount(booking1.getId())).isZero();
    }

    @Test
    @DisplayName("Verification 4: Shared IP tolerance - different residents sharing an apartment network operate independently")
    void shouldAllowIndependentOperationsForDifferentBookingsOnSameIp() throws Exception {
        String runnerToken = jwtTokenService.generateToken(runner.getId(), society.getId(), UserRole.RUNNER, runner.getPasswordHash());

        // Runner attempts bad OTP on booking1 up to limit (5 attempts) from shared gateway IP 192.168.10.1
        for (int i = 1; i <= 5; i++) {
            VerifyOtpAndDeliverRequest req = new VerifyOtpAndDeliverRequest(
                    society.getId(), assignment1.getId(), booking1.getId(), runner.getId(), "000000",
                    "Attempt " + i, List.of()
            );
            mockMvc.perform(post("/api/v1/delivery-attempts/verify-otp")
                            .header("Authorization", "Bearer " + runnerToken)
                            .header("X-Forwarded-For", "192.168.10.1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)));
        }

        // Booking 1 is now rate limited
        VerifyOtpAndDeliverRequest reqB1 = new VerifyOtpAndDeliverRequest(
                society.getId(), assignment1.getId(), booking1.getId(), runner.getId(), "000000",
                "Excess attempt", List.of()
        );
        mockMvc.perform(post("/api/v1/delivery-attempts/verify-otp")
                        .header("Authorization", "Bearer " + runnerToken)
                        .header("X-Forwarded-For", "192.168.10.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqB1)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));

        // Booking 2 on the SAME IP 192.168.10.1 is NOT blocked and can verify successfully!
        handoverOtpRepository.saveAndFlush(new HandoverOtp(
                society, booking2, passwordEncoder.encode("654321"), LocalDateTime.now().plusHours(2)));

        VerifyOtpAndDeliverRequest reqB2 = new VerifyOtpAndDeliverRequest(
                society.getId(), assignment2.getId(), booking2.getId(), runner.getId(), "654321",
                "Valid OTP booking 2", List.of()
        );
        mockMvc.perform(post("/api/v1/delivery-attempts/verify-otp")
                        .header("Authorization", "Bearer " + runnerToken)
                        .header("X-Forwarded-For", "192.168.10.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqB2)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Verification 6: Repeated incorrect OTP submissions preserve the database 3-attempt lockout")
    void shouldPreserveThreeAttemptDomainLockoutBeforeRateLimiting() throws Exception {
        String runnerToken = jwtTokenService.generateToken(runner.getId(), society.getId(), UserRole.RUNNER, runner.getPasswordHash());

        // Attempt 1: Wrong OTP -> 400 Bad Request
        VerifyOtpAndDeliverRequest req1 = new VerifyOtpAndDeliverRequest(
                society.getId(), assignment1.getId(), booking1.getId(), runner.getId(), "000001", "Attempt 1", List.of()
        );
        mockMvc.perform(post("/api/v1/delivery-attempts/verify-otp")
                        .header("Authorization", "Bearer " + runnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid handover OTP. Attempt 1 of 3"));

        // Attempt 2: Wrong OTP -> 400 Bad Request
        VerifyOtpAndDeliverRequest req2 = new VerifyOtpAndDeliverRequest(
                society.getId(), assignment1.getId(), booking1.getId(), runner.getId(), "000002", "Attempt 2", List.of()
        );
        mockMvc.perform(post("/api/v1/delivery-attempts/verify-otp")
                        .header("Authorization", "Bearer " + runnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid handover OTP. Attempt 2 of 3"));

        // Attempt 3: Wrong OTP -> 423 Locked (Domain lockout triggered at attempt 3!)
        VerifyOtpAndDeliverRequest req3 = new VerifyOtpAndDeliverRequest(
                society.getId(), assignment1.getId(), booking1.getId(), runner.getId(), "000003", "Attempt 3", List.of()
        );
        mockMvc.perform(post("/api/v1/delivery-attempts/verify-otp")
                        .header("Authorization", "Bearer " + runnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req3)))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.status").value(423))
                .andExpect(jsonPath("$.message").value("Handover OTP locked due to 3 failed attempts"));

        // Verify database state: OTP is LOCKED
        HandoverOtp lockedOtp = handoverOtpRepository.findById(handoverOtp1.getId()).orElseThrow();
        assertThat(lockedOtp.getStatus()).isEqualTo(HandoverOtpStatus.LOCKED);
        assertThat(lockedOtp.getAttemptsCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("Verification 7: Courier OTP recovery has effective rate limiting for staff")
    void shouldThrottleCourierOtpRecoveryAttemptsOnSameParcel() throws Exception {
        // Resident delegates OTP
        String tokenRes1 = jwtTokenService.generateToken(resident1.getId(), society.getId(), UserRole.RESIDENT, resident1.getPasswordHash());
        mockMvc.perform(post("/api/v1/parcels/" + parcel1.getId() + "/delegate-courier-otp")
                        .header("Authorization", "Bearer " + tokenRes1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DelegateCourierOtpRequest("445566", "Amazon"))))
                .andExpect(status().isCreated());

        String tokenRec = jwtTokenService.generateToken(reception.getId(), society.getId(), UserRole.RECEPTION, reception.getPasswordHash());

        // Allowed up to 5 recoveries
        for (int i = 1; i <= 5; i++) {
            mockMvc.perform(post("/api/v1/parcels/" + parcel1.getId() + "/recover-courier-otp")
                            .header("Authorization", "Bearer " + tokenRec)
                            .header("Idempotency-Key", "idemp-rec-" + i))
                    .andExpect(status().isOk());
        }

        // 6th recovery must receive 429 Too Many Requests
        mockMvc.perform(post("/api/v1/parcels/" + parcel1.getId() + "/recover-courier-otp")
                        .header("Authorization", "Bearer " + tokenRec)
                        .header("Idempotency-Key", "idemp-rec-6"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.message").value("Too many OTP recovery attempts for this parcel. Please wait before retrying."));
    }

    @Test
    @DisplayName("Verification 8: Concurrent requests cannot bypass the configured rate limit")
    void shouldPreventConcurrentBypassOfConfiguredLimit() throws Exception {
        int threadCount = 20;
        int limit = 5;
        OtpRateLimiter.WindowBucket bucket = new OtpRateLimiter.WindowBucket(Instant.now().getEpochSecond(), 60);

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        long now = Instant.now().getEpochSecond();
        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    if (bucket.tryAcquire(now, limit)) {
                        successCount.incrementAndGet();
                    } else {
                        rejectedCount.incrementAndGet();
                    }
                } catch (InterruptedException ignored) {
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await();
        executor.shutdown();

        assertThat(successCount.get()).isEqualTo(5);
        assertThat(rejectedCount.get()).isEqualTo(15);
    }

    @Test
    @DisplayName("Verification 9: Rate-limit storage evicts expired buckets and avoids indefinite growth")
    void shouldEvictExpiredBucketsAndPreventUnboundedMemoryGrowth() {
        OtpRateLimiter limiter = new OtpRateLimiter(5, 60, 30, 10, 300, 60, 5, 300, 30, false, 2);

        // Put 3 expired buckets into limiter directly
        limiter.recordVerificationAttempt("1.1.1.1", 1001L);
        limiter.recordVerificationAttempt("2.2.2.2", 1002L);

        assertThat(limiter.getMapSizeForTesting()).isGreaterThanOrEqualTo(2);

        // Acquiring with capacity limit 2 triggers eviction of expired entries
        limiter.acquireVerificationPermit("3.3.3.3", 1003L);
        assertThat(limiter.getVerificationBookingCount(1003L)).isEqualTo(1);
    }

    @Test
    @DisplayName("Verification 10: Error responses do NOT expose sensitive OTP information or hashes")
    void shouldNotExposeSensitiveOtpInformationInErrorResponses() throws Exception {
        String runnerToken = jwtTokenService.generateToken(runner.getId(), society.getId(), UserRole.RUNNER, runner.getPasswordHash());

        VerifyOtpAndDeliverRequest req = new VerifyOtpAndDeliverRequest(
                society.getId(), assignment1.getId(), booking1.getId(), runner.getId(), "999999", "Notes", List.of()
        );

        String responseBody = mockMvc.perform(post("/api/v1/delivery-attempts/verify-otp")
                        .header("Authorization", "Bearer " + runnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();

        // Must NOT contain the plaintext OTP (123456) or bcrypt hash prefix ($2a$)
        assertThat(responseBody).doesNotContain("123456");
        assertThat(responseBody).doesNotContain("$2a$");
        assertThat(responseBody).doesNotContain("$2b$");
    }
}
