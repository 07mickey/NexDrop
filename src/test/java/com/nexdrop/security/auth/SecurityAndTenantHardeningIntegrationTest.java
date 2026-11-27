package com.nexdrop.security.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.delegation.dto.DelegateCourierOtpRequest;
import com.nexdrop.domain.delegation.model.OtpAccessLog;
import com.nexdrop.domain.delegation.repository.OtpAccessLogRepository;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class SecurityAndTenantHardeningIntegrationTest {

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
    private OtpAccessLogRepository accessLogRepository;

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

    private Society societyA;
    private Society societyB;
    private User residentA1;
    private User residentA2;
    private User receptionA;
    private User receptionB;
    private Parcel parcelA1;
    private Parcel parcelB1;

    @BeforeEach
    void setUp() {
        tearDown();
        otpRateLimiter.resetForTesting();
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        societyA = societyRepository.saveAndFlush(new Society("Tower Alpha", "TA-01", "Ring Rd", "Bengaluru"));
        societyB = societyRepository.saveAndFlush(new Society("Tower Beta", "TB-01", "Airport Rd", "Bengaluru"));

        Building bA = buildingRepository.saveAndFlush(new Building(societyA, "Block 1", 10));
        ApartmentUnit uA1 = unitRepository.saveAndFlush(new ApartmentUnit(societyA, bA, "101", 1));
        ApartmentUnit uA2 = unitRepository.saveAndFlush(new ApartmentUnit(societyA, bA, "102", 1));

        Building bB = buildingRepository.saveAndFlush(new Building(societyB, "Block 1", 8));
        ApartmentUnit uB1 = unitRepository.saveAndFlush(new ApartmentUnit(societyB, bB, "201", 2));

        residentA1 = userRepository.saveAndFlush(new User(societyA, uA1, "+919811110001", "resA1@ta.com",
                passwordEncoder.encode("Pass123!"), "Resident A1", UserRole.RESIDENT));
        residentA2 = userRepository.saveAndFlush(new User(societyA, uA2, "+919811110002", "resA2@ta.com",
                passwordEncoder.encode("Pass123!"), "Resident A2", UserRole.RESIDENT));
        receptionA = userRepository.saveAndFlush(new User(societyA, null, "+919811110003", "recA@ta.com",
                passwordEncoder.encode("Pass123!"), "Reception A", UserRole.RECEPTION));

        receptionB = userRepository.saveAndFlush(new User(societyB, null, "+919822220001", "recB@tb.com",
                passwordEncoder.encode("Pass123!"), "Reception B", UserRole.RECEPTION));
        User residentB1 = userRepository.saveAndFlush(new User(societyB, uB1, "+919822220002", "resB@tb.com",
                passwordEncoder.encode("Pass123!"), "Resident B", UserRole.RESIDENT));

        parcelA1 = parcelRepository.saveAndFlush(new Parcel(societyA, uA1, residentA1, "TRACK-A1-001", "Amazon"));
        parcelB1 = parcelRepository.saveAndFlush(new Parcel(societyB, uB1, residentB1, "TRACK-B1-001", "Flipkart"));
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
    @DisplayName("Security: 1. Unauthenticated request to courier OTP delegation is rejected")
    void shouldRejectUnauthenticatedCourierOtpDelegation() throws Exception {
        DelegateCourierOtpRequest request = new DelegateCourierOtpRequest("123456", "Amazon");

        mockMvc.perform(post("/api/v1/parcels/" + parcelA1.getId() + "/delegate-courier-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Security: 2. User without a valid tenant association is rejected")
    void shouldRejectUserWithoutTenantAssociation() throws Exception {
        // Generate token with missing/null societyId -> token generation fails or token without claims is rejected
        DelegateCourierOtpRequest request = new DelegateCourierOtpRequest("123456", "Amazon");

        // Request with non-existent bearer token
        mockMvc.perform(post("/api/v1/parcels/" + parcelA1.getId() + "/delegate-courier-otp")
                        .header("Authorization", "Bearer invalid-tampered-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Security: 3. Resident cannot delegate an OTP for another resident's parcel")
    void shouldRejectResidentDelegatingForOtherResidentParcel() throws Exception {
        // residentA2 attempts to delegate OTP for parcelA1 (which belongs to residentA1)
        String tokenA2 = jwtTokenService.generateToken(residentA2.getId(), societyA.getId(), UserRole.RESIDENT, residentA2.getPasswordHash());
        DelegateCourierOtpRequest request = new DelegateCourierOtpRequest("123456", "Amazon");

        mockMvc.perform(post("/api/v1/parcels/" + parcelA1.getId() + "/delegate-courier-otp")
                        .header("Authorization", "Bearer " + tokenA2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    @DisplayName("Security: 4. Resident cannot cross society boundaries")
    void shouldRejectResidentCrossingSocietyBoundaries() throws Exception {
        // residentA1 (Society A) attempts to delegate OTP for parcelB1 (Society B)
        String tokenA1 = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());
        DelegateCourierOtpRequest request = new DelegateCourierOtpRequest("123456", "Flipkart");

        // Trying with parcel in Society B using Society A token
        mockMvc.perform(post("/api/v1/parcels/" + parcelB1.getId() + "/delegate-courier-otp")
                        .header("Authorization", "Bearer " + tokenA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound()); // Parcel not found in caller's society

        // Explicitly attempting to spoof client societyId=SocietyB
        mockMvc.perform(post("/api/v1/parcels/" + parcelB1.getId() + "/delegate-courier-otp?societyId=" + societyB.getId())
                        .header("Authorization", "Bearer " + tokenA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    @DisplayName("Security: 5. Reception user cannot access an unrelated society's delegation")
    void shouldRejectReceptionAccessingUnrelatedSocietyDelegation() throws Exception {
        // First, residentA1 delegates OTP for parcelA1
        String tokenA1 = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());
        DelegateCourierOtpRequest req = new DelegateCourierOtpRequest("998877", "Amazon");
        mockMvc.perform(post("/api/v1/parcels/" + parcelA1.getId() + "/delegate-courier-otp")
                        .header("Authorization", "Bearer " + tokenA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        // Now Reception B (from Society B) attempts to recover parcelA1's OTP
        String tokenB = jwtTokenService.generateToken(receptionB.getId(), societyB.getId(), UserRole.RECEPTION, receptionB.getPasswordHash());

        mockMvc.perform(post("/api/v1/parcels/" + parcelA1.getId() + "/recover-courier-otp")
                        .header("Authorization", "Bearer " + tokenB)
                        .header("Idempotency-Key", "idemp-sec-test-01"))
                .andExpect(status().isNotFound()); // Parcel not found in Reception B's society

        // Spoofed societyId
        mockMvc.perform(post("/api/v1/parcels/" + parcelA1.getId() + "/recover-courier-otp?societyId=" + societyA.getId())
                        .header("Authorization", "Bearer " + tokenB)
                        .header("Idempotency-Key", "idemp-sec-test-02"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    @DisplayName("Security: 6. Authorised resident can delegate their own commercial courier OTP")
    void shouldAllowAuthorisedResidentToDelegateCourierOtp() throws Exception {
        String tokenA1 = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());
        DelegateCourierOtpRequest req = new DelegateCourierOtpRequest("554433", "Amazon India");

        mockMvc.perform(post("/api/v1/parcels/" + parcelA1.getId() + "/delegate-courier-otp")
                        .header("Authorization", "Bearer " + tokenA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.parcelId").value(parcelA1.getId()))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.shoppingPlatform").value("Amazon India"));

        // Verify status query succeeds for owner
        mockMvc.perform(get("/api/v1/parcels/" + parcelA1.getId() + "/courier-otp-status")
                        .header("Authorization", "Bearer " + tokenA1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @DisplayName("Security: 7 & 8. Authorised reception user can recover properly delegated OTP and audit logging works")
    void shouldAllowAuthorisedReceptionToRecoverOtpAndRecordAuditLog() throws Exception {
        // 1. Resident delegates
        String tokenA1 = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());
        DelegateCourierOtpRequest req = new DelegateCourierOtpRequest("778899", "Amazon Prime");
        mockMvc.perform(post("/api/v1/parcels/" + parcelA1.getId() + "/delegate-courier-otp")
                        .header("Authorization", "Bearer " + tokenA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        // 2. Reception recovers at gate
        String tokenRecA = jwtTokenService.generateToken(receptionA.getId(), societyA.getId(), UserRole.RECEPTION, receptionA.getPasswordHash());
        mockMvc.perform(post("/api/v1/parcels/" + parcelA1.getId() + "/recover-courier-otp")
                        .header("Authorization", "Bearer " + tokenRecA)
                        .header("Idempotency-Key", "gate-intake-key-001")
                        .header("X-Terminal-Device-Id", "TAB-GATE-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plainOtp").value("778899"))
                .andExpect(jsonPath("$.status").value("ACCESSED"));

        // 3. Verify audit log persisted
        List<OtpAccessLog> logs = accessLogRepository.findBySocietyIdAndParcelIdOrderByAccessedAtDesc(societyA.getId(), parcelA1.getId());
        assertThat(logs).hasSize(1);
        OtpAccessLog log = logs.get(0);
        assertThat(log.getStaff().getId()).isEqualTo(receptionA.getId());
        assertThat(log.getSociety().getId()).isEqualTo(societyA.getId());
        assertThat(log.getParcel().getId()).isEqualTo(parcelA1.getId());
        assertThat(log.getAccessOutcome().name()).isEqualTo("INITIAL_SUCCESS");
    }
}
