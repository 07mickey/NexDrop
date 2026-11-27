package com.nexdrop.domain.parcel;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.nexdrop.config.TestFixtureDataInitializer;
import com.nexdrop.domain.parcel.dto.CreateParcelRequestDto;
import com.nexdrop.domain.parcel.dto.RequestOtpAccessRequest;
import com.nexdrop.domain.parcel.dto.RespondOtpAccessRequest;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.parcel.service.ParcelOtpAuthorizationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.LocalDateTime;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.UserRole;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles({"test", "test-fixtures"})
public class ParcelOtpAuthorizationIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private TestFixtureDataInitializer testFixtureDataInitializer;

    @Autowired
    private ParcelRepository parcelRepository;

    @Autowired
    private com.nexdrop.domain.user.repository.UserRepository userRepository;

    @Autowired
    private com.nexdrop.domain.user.repository.SocietyRepository societyRepository;

    @Autowired
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @Autowired
    private ParcelOtpAuthorizationService authorizationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private com.nexdrop.security.auth.LoginRateLimiter loginRateLimiter;

    @Autowired
    private com.nexdrop.security.auth.OtpRateLimiter otpRateLimiter;

    private MockMvc mockMvc;
    private String residentToken;
    private String receptionToken;
    private String adminToken;
    private Long residentId;
    private Long staffId;
    private Long fixtureSocietyId;

    @BeforeEach
    void setUp() throws Exception {
        if (objectMapper == null) {
            objectMapper = new ObjectMapper();
        }
        objectMapper.registerModule(new JavaTimeModule());

        mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        if (loginRateLimiter != null) {
            loginRateLimiter.resetAll();
        }
        if (otpRateLimiter != null) {
            otpRateLimiter.resetForTesting();
        }

        testFixtureDataInitializer.onApplicationReady();
        Society fixtureSociety = societyRepository.findByCode("TF-01")
                .orElseGet(() -> societyRepository.findAll().stream().findFirst().orElseThrow());
        fixtureSocietyId = fixtureSociety.getId();

        // 1. Login Resident (+919200000002)
        String resLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                    "phoneNumber": "+919200000002",
                                    "password": "ResidentPass123!",
                                    "societyId": %d
                                }
                                """, fixtureSocietyId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        residentToken = objectMapper.readTree(resLogin).get("accessToken").asText();
        residentId = objectMapper.readTree(resLogin).get("user").get("id").asLong();

        // 2. Login Reception (+919100000001)
        String recLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                    "phoneNumber": "+919100000001",
                                    "password": "StaffPass123!",
                                    "societyId": %d
                                }
                                """, fixtureSocietyId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        receptionToken = objectMapper.readTree(recLogin).get("accessToken").asText();
        staffId = objectMapper.readTree(recLogin).get("user").get("id").asLong();

        // 3. Login Admin (+919400000004)
        String adminLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                    "phoneNumber": "+919400000004",
                                    "password": "AdminPass123!",
                                    "societyId": %d
                                }
                                """, fixtureSocietyId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        adminToken = objectMapper.readTree(adminLogin).get("accessToken").asText();
    }

    @AfterEach
    void tearDown() {
        if (loginRateLimiter != null) {
            loginRateLimiter.resetAll();
        }
        if (otpRateLimiter != null) {
            otpRateLimiter.resetForTesting();
        }
        jdbcTemplate.update("DELETE FROM delivery_attempts");
        jdbcTemplate.update("DELETE FROM handover_otps");
        jdbcTemplate.update("DELETE FROM delivery_assignments");
        jdbcTemplate.update("DELETE FROM booking_parcels");
        jdbcTemplate.update("DELETE FROM delivery_bookings");
        jdbcTemplate.update("DELETE FROM delivery_slots");
        jdbcTemplate.update("DELETE FROM notifications");
        jdbcTemplate.update("DELETE FROM parcel_otp_authorization_history");
        jdbcTemplate.update("DELETE FROM parcel_otp_authorizations");
        jdbcTemplate.update("DELETE FROM parcel_photos");
        jdbcTemplate.update("DELETE FROM parcel_intakes");
        jdbcTemplate.update("DELETE FROM parcel_history");
        jdbcTemplate.update("DELETE FROM parcels");
    }

    @Test
    @DisplayName("Resident creates parcel request with delivery OTP: Encrypted at rest, never exposed in normal APIs")
    void testResidentCreatesParcelWithOtp() throws Exception {
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId,
                residentId,
                null,
                "Amazon Logistics",
                "Ergonomic Keyboard",
                "AMZ-OTP-101",
                LocalDate.now().plusDays(1),
                "Leave with reception",
                true,
                "849201"
        );

        MvcResult res = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.trackingNumber").value("AMZ-OTP-101"))
                .andExpect(jsonPath("$.isOtpRequired").value(true))
                .andExpect(jsonPath("$.otpAuthorizationStatus").value("INITIAL_AVAILABLE"))
                // SECURITY CHECK: Plaintext or ciphertext OTP must NEVER be in response
                .andExpect(jsonPath("$.otpValue").doesNotExist())
                .andExpect(jsonPath("$.encryptedOtp").doesNotExist())
                .andReturn();

        Long parcelId = objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();

        // Verify DB row has AES-GCM ciphertext, NOT plaintext
        Parcel dbParcel = parcelRepository.findById(parcelId).orElseThrow();
        assertThat(dbParcel.getIsOtpRequired()).isTrue();
        assertThat(dbParcel.getEncryptedOtp()).isNotNull();
        assertThat(dbParcel.getEncryptedOtp()).isNotEqualTo("849201");
        assertThat(dbParcel.getInitializationVector()).isNotNull();
        assertThat(dbParcel.getAuthTag()).isNotNull();
    }

    @Test
    @DisplayName("Resident creates parcel request WITHOUT OTP: Reception processes directly without OTP workflow")
    void testResidentCreatesParcelWithoutOtp() throws Exception {
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId,
                residentId,
                null,
                "Blue Dart",
                "Books and documents",
                "BLU-NOOTP-202",
                LocalDate.now(),
                "Direct intake permitted",
                false,
                null
        );

        mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.trackingNumber").value("BLU-NOOTP-202"))
                .andExpect(jsonPath("$.isOtpRequired").value(false))
                .andExpect(jsonPath("$.otpAuthorizationStatus").value("NONE"));
    }

    @Test
    @DisplayName("Initial Reveal: Reception immediately reveals OTP without prior approval; initial entitlement is consumed")
    void testInitialOneTimeRevealWithoutPriorApproval() throws Exception {
        // 1. Resident registers parcel with OTP
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Amazon Logistics", "Headphones", "AMZ-INIT-101",
                LocalDate.now(), null, true, "773322"
        );

        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.otpAuthorizationStatus").value("INITIAL_AVAILABLE"))
                .andExpect(jsonPath("$.initialRevealConsumed").value(false))
                .andReturn().getResponse().getContentAsString();

        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        // 2. Reception immediately reveals OTP via initial-reveal endpoint WITHOUT any prior request or approval
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/initial-reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parcelId").value(parcelId))
                .andExpect(jsonPath("$.plainOtp").value("773322"))
                .andExpect(jsonPath("$.consumedAt").isNotEmpty());

        // 3. Database state: initialRevealConsumed must be TRUE
        Parcel dbParcel = parcelRepository.findById(parcelId).orElseThrow();
        assertThat(dbParcel.getInitialRevealConsumed()).isTrue();
        assertThat(dbParcel.getInitialRevealedAt()).isNotNull();
        assertThat(dbParcel.getInitialRevealedByStaff()).isNotNull();
        assertThat(dbParcel.getInitialRevealedByStaff().getId()).isEqualTo(staffId);

        // 4. Second attempt to call initial-reveal must be rejected (400 Bad Request: Already Consumed)
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/initial-reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isBadRequest());

        // 5. Verify Resident Notification was sent
        Integer notifCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND message LIKE '%viewed your delivery OTP%'",
                Integer.class, residentId);
        assertThat(notifCount).isGreaterThan(0);
    }

    @Test
    @DisplayName("Concurrency: Simultaneous initial reveal attempts allow exactly one success")
    void testConcurrentInitialRevealAttempts() throws Exception {
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "DHL Express", "Important Document", "DHL-INIT-CONC",
                LocalDate.now(), null, true, "449911"
        );

        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        int threads = 4;
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threads);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        for (int i = 0; i < threads; i++) {
            new Thread(() -> {
                try {
                    startLatch.await();
                    authorizationService.revealInitialOtp(parcelId, fixtureSocietyId, staffId);
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            }).start();
        }

        startLatch.countDown();
        doneLatch.await();

        // Invariant: Exactly 1 thread succeeded, other 3 failed safely
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failCount.get()).isEqualTo(threads - 1);

        Parcel dbParcel = parcelRepository.findById(parcelId).orElseThrow();
        assertThat(dbParcel.getInitialRevealConsumed()).isTrue();
    }

    @Test
    @DisplayName("Complete OTP Lifecycle: Reception Request -> Resident Approve -> Single-Use Reveal -> Consumed -> Re-Request")
    void testCompleteOtpLifecycle() throws Exception {
        // 1. Resident registers parcel with OTP
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Flipkart", "Smartphone", "FLP-88219",
                LocalDate.now(), null, true, "914820"
        );

        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        // 2. Reception requests OTP access
        RequestOtpAccessRequest staffReq = new RequestOtpAccessRequest("Flipkart delivery arrived at front desk");
        String reqJson = mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/request")
                        .header("Authorization", "Bearer " + receptionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(staffReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andExpect(jsonPath("$.parcelId").value(parcelId))
                .andExpect(jsonPath("$.staffId").value(staffId))
                .andReturn().getResponse().getContentAsString();

        Long authId = objectMapper.readTree(reqJson).get("id").asLong();

        // 3. Reception attempts to reveal BEFORE approval -> Must fail
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().is4xxClientError());

        // 4. Resident approves OTP access
        RespondOtpAccessRequest approveReq = new RespondOtpAccessRequest("Approved for gate intake");
        mockMvc.perform(patch("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/approve")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(approveReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty());

        // 5. Reception reveals OTP -> Success exactly once!
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parcelId").value(parcelId))
                .andExpect(jsonPath("$.plainOtp").value("914820"))
                .andExpect(jsonPath("$.consumedAt").isNotEmpty());

        // 6. Reception attempts to reveal a SECOND time using the SAME grant -> Must fail (single-use enforced!)
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().is4xxClientError());

        // 7. Reception requests access AGAIN after consumption -> Creates NEW authorization in REQUESTED status
        String secondReqJson = mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/request")
                        .header("Authorization", "Bearer " + receptionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RequestOtpAccessRequest("Need OTP again; courier retry"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andReturn().getResponse().getContentAsString();

        Long secondAuthId = objectMapper.readTree(secondReqJson).get("id").asLong();
        assertThat(secondAuthId).isNotEqualTo(authId);
    }

    @Test
    @DisplayName("Resident Deny and Revoke Workflows")
    void testDenyAndRevokeWorkflows() throws Exception {
        // Register parcel
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Delhivery", "Watch", "DLH-992", null, null, true, "1234"
        );
        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        // 1. Staff requests access
        String reqJson = mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/request")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long authId = objectMapper.readTree(reqJson).get("id").asLong();

        // 2. Resident denies access
        mockMvc.perform(patch("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/deny")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DENIED"));

        // Staff reveal on denied grant fails
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().is4xxClientError());

        // 3. Staff requests access again
        String reqJson2 = mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/request")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long authId2 = objectMapper.readTree(reqJson2).get("id").asLong();

        // 4. Resident approves
        mockMvc.perform(patch("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId2 + "/approve")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // 5. Resident revokes before consumption
        mockMvc.perform(patch("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId2 + "/revoke")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVOKED"));

        // Staff reveal on revoked grant fails
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId2 + "/reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("Concurrency: Simultaneous reveals for same authorization grant allows exactly one success")
    void testConcurrentRevealAttempts() throws Exception {
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Amazon", "Kindle", "KND-7711", null, null, true, "554433"
        );
        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andReturn().getResponse().getContentAsString();
        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        String reqJson = mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/request")
                        .header("Authorization", "Bearer " + receptionToken))
                .andReturn().getResponse().getContentAsString();
        Long authId = objectMapper.readTree(reqJson).get("id").asLong();

        // Resident approves
        mockMvc.perform(patch("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/approve")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk());

        // Concurrency test with CountDownLatch
        int threads = 4;
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threads);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        for (int i = 0; i < threads; i++) {
            new Thread(() -> {
                try {
                    startLatch.await();
                    authorizationService.revealOtp(parcelId, authId, fixtureSocietyId, staffId);
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            }).start();
        }

        startLatch.countDown();
        doneLatch.await();

        // Invariant: Exactly 1 thread succeeded, other 3 failed safely!
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failCount.get()).isEqualTo(threads - 1);
    }

    @Test
    @DisplayName("Security & Access Control: IDOR and cross-role violation rejections")
    void testSecurityAndAccessControl() throws Exception {
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Amazon", "Tablet", "SEC-001", null, null, true, "998877"
        );
        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andReturn().getResponse().getContentAsString();
        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        // 1. Resident role CANNOT request OTP access (Reception only)
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/request")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden());

        // 2. Reception role CANNOT create parcel request (Resident only)
        mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + receptionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Security: Admin and Resident roles cannot reveal delivery OTP (Least Privilege)")
    void testUnauthorizedRolesCannotRevealOtp() throws Exception {
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Amazon", "Watch", "SEC-ROLE-001", null, null, true, "123456"
        );
        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        // 1. Admin attempting initial reveal -> 403 Forbidden
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/initial-reveal")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // 2. Resident attempting initial reveal -> 403 Forbidden
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/initial-reveal")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden());

        // Receptionist reveals initial OTP
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/initial-reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isOk());

        // Subsequent repeat request created and approved
        String reqJson = mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/request")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long authId = objectMapper.readTree(reqJson).get("id").asLong();

        mockMvc.perform(patch("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/approve")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk());

        // 3. Admin attempting subsequent reveal -> 403 Forbidden
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/reveal")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // 4. Resident attempting subsequent reveal -> 403 Forbidden
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/reveal")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Security: Another staff member cannot reveal a grant assigned to a specific receptionist")
    void testStaffCannotReuseAnotherStaffGrant() throws Exception {
        // Seed a second receptionist in society 1
        Society society = societyRepository.findById(fixtureSocietyId).orElseThrow();
        userRepository.findByPhoneNumber("+919100000099").forEach(userRepository::delete);
        User staff2 = new User(society, null, "+919100000099", "staff2@po.com", passwordEncoder.encode("StaffPass123!"), "Staff Two", UserRole.RECEPTION);
        userRepository.save(staff2);

        // Login Staff 2
        String staff2Login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                    "phoneNumber": "+919100000099",
                                    "password": "StaffPass123!",
                                    "societyId": %d
                                }
                                """, fixtureSocietyId)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String staff2Token = objectMapper.readTree(staff2Login).get("accessToken").asText();

        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Amazon", "Phone", "STAFF-GRANT-01", null, null, true, "554433"
        );
        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andReturn().getResponse().getContentAsString();
        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        // Consume initial reveal
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/initial-reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isOk());

        // Staff 1 requests repeat authorization
        String reqJson = mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/request")
                        .header("Authorization", "Bearer " + receptionToken))
                .andReturn().getResponse().getContentAsString();
        Long authId = objectMapper.readTree(reqJson).get("id").asLong();

        // Resident approves for Staff 1
        mockMvc.perform(patch("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/approve")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk());

        // Staff 2 attempts to reveal Staff 1's grant -> Must be rejected (403 Forbidden)
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/reveal")
                        .header("Authorization", "Bearer " + staff2Token))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Security: NULL expiry or expired grant cannot be revealed")
    void testExpiredAndNullExpiryGrantCannotBeRevealed() throws Exception {
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Amazon", "Laptop", "EXP-001", null, null, true, "991122"
        );
        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andReturn().getResponse().getContentAsString();
        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        // Initial reveal
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/initial-reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isOk());

        // Request repeat
        String reqJson = mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/request")
                        .header("Authorization", "Bearer " + receptionToken))
                .andReturn().getResponse().getContentAsString();
        Long authId = objectMapper.readTree(reqJson).get("id").asLong();

        // Resident approves
        mockMvc.perform(patch("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/approve")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk());

        // Test Case A: Corrupted NULL expiry in DB -> must not bypass expiry
        jdbcTemplate.update("UPDATE parcel_otp_authorizations SET expires_at = NULL WHERE id = ?", authId);

        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isBadRequest());

        // Test Case B: Expired timestamp in DB -> must not be revealed
        LocalDateTime past = LocalDateTime.now().minusMinutes(20);
        jdbcTemplate.update("UPDATE parcel_otp_authorizations SET status = 'APPROVED', expires_at = ? WHERE id = ?", past, authId);

        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/" + authId + "/reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Security: Cross-parcel authorization ID manipulation (IDOR) is rejected")
    void testCrossParcelAuthorizationManipulation() throws Exception {
        // Parcel 1
        CreateParcelRequestDto req1 = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Amazon", "Item 1", "PARCEL-1-IDOR", null, null, true, "111111"
        );
        String c1 = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andReturn().getResponse().getContentAsString();
        Long parcelId1 = objectMapper.readTree(c1).get("id").asLong();

        // Parcel 2
        CreateParcelRequestDto req2 = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Flipkart", "Item 2", "PARCEL-2-IDOR", null, null, true, "222222"
        );
        String c2 = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andReturn().getResponse().getContentAsString();
        Long parcelId2 = objectMapper.readTree(c2).get("id").asLong();

        // Consume initial reveal on Parcel 1
        mockMvc.perform(post("/api/v1/parcels/" + parcelId1 + "/otp-authorizations/initial-reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isOk());

        // Create repeat auth on Parcel 1
        String reqJson = mockMvc.perform(post("/api/v1/parcels/" + parcelId1 + "/otp-authorizations/request")
                        .header("Authorization", "Bearer " + receptionToken))
                .andReturn().getResponse().getContentAsString();
        Long authId1 = objectMapper.readTree(reqJson).get("id").asLong();

        mockMvc.perform(patch("/api/v1/parcels/" + parcelId1 + "/otp-authorizations/" + authId1 + "/approve")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk());

        // Attacker attempts to use authId1 on Parcel 2 path -> Must be rejected (400 Bad Request)
        mockMvc.perform(post("/api/v1/parcels/" + parcelId2 + "/otp-authorizations/" + authId1 + "/reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Security: Non-OTP parcel cannot use reveal endpoint")
    void testParcelWithoutOtpCannotUseReveal() throws Exception {
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Blue Dart", "Document", "NO-OTP-001", null, null, false, null
        );
        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andReturn().getResponse().getContentAsString();
        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/initial-reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Security: Legacy recover-courier-otp cannot bypass or leak pre-registered parcel OTP")
    void testLegacyCourierDelegationCannotLeakPreRegisteredOtp() throws Exception {
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Amazon", "Phone", "LEGACY-BYPASS-01", null, null, true, "987654"
        );
        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andReturn().getResponse().getContentAsString();
        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        // Attempting to recover OTP via legacy endpoint must fail and never return 987654
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/recover-courier-otp")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.plainOtp").doesNotExist())
                .andExpect(content().string(not(containsString("987654"))));
    }

    @Test
    @DisplayName("Transaction Safety: Decryption failure triggers rollback; initial reveal remains unconsumed")
    void testDecryptionFailureRollback() throws Exception {
        CreateParcelRequestDto req = new CreateParcelRequestDto(
                fixtureSocietyId, residentId, null,
                "Amazon", "Speaker", "CORRUPT-OTP-01", null, null, true, "112233"
        );
        String createJson = mockMvc.perform(post("/api/v1/parcels/request")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andReturn().getResponse().getContentAsString();
        Long parcelId = objectMapper.readTree(createJson).get("id").asLong();

        // Corrupt auth tag in DB to simulate crypto tampering or decryption failure
        jdbcTemplate.update("UPDATE parcels SET auth_tag = 'corrupted_tag_val=' WHERE id = ?", parcelId);

        // Call initial reveal -> must fail
        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/otp-authorizations/initial-reveal")
                        .header("Authorization", "Bearer " + receptionToken))
                .andExpect(status().is5xxServerError());

        // Transaction rollback invariant: initial_reveal_consumed MUST STILL BE FALSE!
        Parcel dbParcel = parcelRepository.findById(parcelId).orElseThrow();
        assertThat(dbParcel.getInitialRevealConsumed()).isFalse();
    }
}
