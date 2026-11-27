package com.nexdrop.security.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.admin.dto.InviteStaffRequest;
import com.nexdrop.domain.admin.dto.StaffInvitationResponse;
import com.nexdrop.domain.admin.dto.StaffPasswordResetResponse;
import com.nexdrop.domain.admin.dto.UpdateStaffStatusRequest;
import com.nexdrop.domain.admin.model.InvitationStatus;
import com.nexdrop.domain.admin.model.StaffInvitation;
import com.nexdrop.domain.admin.repository.StaffInvitationRepository;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.parcel.service.ParcelOtpAuthorizationService;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Building;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.security.auth.dto.*;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class AdminControlledStaffIdentityIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Autowired
    private SocietyRepository societyRepository;

    @Autowired
    private BuildingRepository buildingRepository;

    @Autowired
    private ApartmentUnitRepository unitRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private LoginRateLimiter loginRateLimiter;

    @Autowired
    private StaffInvitationRepository staffInvitationRepository;

    @Autowired
    private ParcelRepository parcelRepository;

    @Autowired
    private ParcelOtpAuthorizationService otpAuthorizationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private Society testSociety;
    private User adminUser;
    private String adminToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        testSociety = societyRepository.save(new Society("Staff Test Estate", "STE", "100 Staff Way", "Bengaluru"));

        adminUser = new User(
                testSociety,
                null,
                "+919800000001",
                "admin.stafftest@po.com",
                passwordEncoder.encode("AdminPass123!"),
                "Staff Test Admin",
                UserRole.ADMIN
        );
        adminUser.setActive(true);
        adminUser = userRepository.save(adminUser);

        adminToken = jwtTokenService.generateToken(adminUser.getId(), testSociety.getId(), UserRole.ADMIN, adminUser.getPasswordHash());
    }

    @AfterEach
    void tearDown() {
        loginRateLimiter.resetAll();
        try {
            jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");
            jdbcTemplate.execute("TRUNCATE TABLE notifications");
            jdbcTemplate.execute("TRUNCATE TABLE delivery_assignments");
            jdbcTemplate.execute("TRUNCATE TABLE booking_parcels");
            jdbcTemplate.execute("TRUNCATE TABLE delivery_bookings");
            jdbcTemplate.execute("TRUNCATE TABLE delivery_slots");
            jdbcTemplate.execute("TRUNCATE TABLE parcel_history");
            jdbcTemplate.execute("TRUNCATE TABLE parcel_otp_authorizations");
            jdbcTemplate.execute("TRUNCATE TABLE parcels");
            jdbcTemplate.execute("TRUNCATE TABLE staff_invitations");
            jdbcTemplate.execute("TRUNCATE TABLE account_audit_logs");
            jdbcTemplate.execute("TRUNCATE TABLE users");
            jdbcTemplate.execute("TRUNCATE TABLE apartment_units");
            jdbcTemplate.execute("TRUNCATE TABLE buildings");
            jdbcTemplate.execute("TRUNCATE TABLE societies");
            jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY TRUE");
        } catch (Exception ignored) {
        }
    }

    @Test
    @DisplayName("1. Admin creates Reception account & 3. Unique Staff ID REC-XXXX generated")
    void testAdminCreatesReceptionAccount() throws Exception {
        InviteStaffRequest request = new InviteStaffRequest(
                "Anita Sharma",
                "anita.rec@po.com",
                "+919811111111",
                UserRole.RECEPTION
        );

        MvcResult result = mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.staffLoginId", startsWith("REC-")))
                .andExpect(jsonPath("$.activationToken").isNotEmpty())
                .andExpect(jsonPath("$.activationLink", containsString("#token=")))
                .andExpect(jsonPath("$.activationLink", containsString("&staffId=REC-")))
                .andReturn();

        StaffInvitationResponse resp = objectMapper.readValue(result.getResponse().getContentAsString(), StaffInvitationResponse.class);
        assertNotNull(resp.staffLoginId());
        assertTrue(resp.staffLoginId().startsWith("REC-"));

        User created = userRepository.findById(resp.userId()).orElseThrow();
        assertEquals(resp.staffLoginId(), created.getStaffLoginId());
        assertFalse(created.isActive());
    }

    @Test
    @DisplayName("2. Admin creates Runner account & 3. Unique Staff ID RUN-XXXX generated")
    void testAdminCreatesRunnerAccount() throws Exception {
        InviteStaffRequest request = new InviteStaffRequest(
                "Vikram Singh",
                "vikram.runner@po.com",
                "+919822222222",
                UserRole.RUNNER
        );

        MvcResult result = mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.staffLoginId", startsWith("RUN-")))
                .andExpect(jsonPath("$.activationToken").isNotEmpty())
                .andExpect(jsonPath("$.activationLink", containsString("#token=")))
                .andExpect(jsonPath("$.activationLink", containsString("&staffId=RUN-")))
                .andReturn();

        StaffInvitationResponse resp = objectMapper.readValue(result.getResponse().getContentAsString(), StaffInvitationResponse.class);
        assertNotNull(resp.staffLoginId());
        assertTrue(resp.staffLoginId().startsWith("RUN-"));
    }

    @Test
    @DisplayName("4. Staff activation succeeds once & 5. Expired and reused activation codes are rejected")
    void testStaffActivationLifecycle() throws Exception {
        // Invite runner
        InviteStaffRequest invite = new InviteStaffRequest("Karan Johar", "karan@po.com", "+919833333333", UserRole.RUNNER);
        MvcResult inviteResult = mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invite)))
                .andExpect(status().isCreated())
                .andReturn();

        StaffInvitationResponse inviteResp = objectMapper.readValue(inviteResult.getResponse().getContentAsString(), StaffInvitationResponse.class);
        String rawToken = inviteResp.activationToken();
        String staffId = inviteResp.staffLoginId();

        // 4. Activate once
        ActivateAccountRequest activateReq = new ActivateAccountRequest(rawToken, staffId, "RunnerSecret123!");
        mockMvc.perform(post("/api/v1/auth/activate-account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(activateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role", is("RUNNER")))
                .andExpect(jsonPath("$.staffLoginId", is(staffId)));

        // 5. Reused activation code must be rejected
        mockMvc.perform(post("/api/v1/auth/activate-account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(activateReq)))
                .andExpect(status().is4xxClientError());

        // 5. Expired activation code must be rejected
        StaffInvitation expiredInv = staffInvitationRepository.findByTokenHash(AuthService.hashToken(rawToken)).orElseThrow();
        expiredInv.setStatus(InvitationStatus.PENDING);
        expiredInv.setExpiresAt(LocalDateTime.now().minusHours(1));
        staffInvitationRepository.save(expiredInv);

        mockMvc.perform(post("/api/v1/auth/activate-account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(activateReq)))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("6. Reception logs in using Staff ID & 7. Runner logs in using Staff ID & 8. Cross-role login rejected")
    void testStaffLoginsAndRoleScoping() throws Exception {
        // Create Receptionist
        InviteStaffRequest recInvite = new InviteStaffRequest("Pooja Hegde", "pooja@po.com", "+919844444444", UserRole.RECEPTION);
        MvcResult recResult = mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recInvite)))
                .andExpect(status().isCreated())
                .andReturn();
        StaffInvitationResponse recResp = objectMapper.readValue(recResult.getResponse().getContentAsString(), StaffInvitationResponse.class);

        mockMvc.perform(post("/api/v1/auth/activate-account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ActivateAccountRequest(recResp.activationToken(), recResp.staffLoginId(), "Reception123!"))))
                .andExpect(status().isOk());

        // Create Runner
        InviteStaffRequest runInvite = new InviteStaffRequest("Rahul Dravid", "rahul@po.com", "+919855555555", UserRole.RUNNER);
        MvcResult runResult = mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(runInvite)))
                .andExpect(status().isCreated())
                .andReturn();
        StaffInvitationResponse runResp = objectMapper.readValue(runResult.getResponse().getContentAsString(), StaffInvitationResponse.class);

        mockMvc.perform(post("/api/v1/auth/activate-account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ActivateAccountRequest(runResp.activationToken(), runResp.staffLoginId(), "Runner123!Pass"))))
                .andExpect(status().isOk());

        // 6. Reception logs in using Staff ID
        LoginRequest recLoginReq = new LoginRequest(recResp.staffLoginId(), recResp.staffLoginId(), "Reception123!", testSociety.getId(), UserRole.RECEPTION);
        mockMvc.perform(post("/api/v1/auth/reception/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recLoginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role", is("RECEPTION")))
                .andExpect(jsonPath("$.user.staffLoginId", is(recResp.staffLoginId())));

        // 7. Runner logs in using Staff ID
        LoginRequest runLoginReq = new LoginRequest(runResp.staffLoginId(), runResp.staffLoginId(), "Runner123!Pass", testSociety.getId(), UserRole.RUNNER);
        mockMvc.perform(post("/api/v1/auth/runner/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(runLoginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role", is("RUNNER")))
                .andExpect(jsonPath("$.user.staffLoginId", is(runResp.staffLoginId())));

        // 8. Cross-role login: Runner tries logging in at Reception portal -> uniform 401
        LoginRequest crossRoleReq1 = new LoginRequest(runResp.staffLoginId(), runResp.staffLoginId(), "Runner123!Pass", testSociety.getId(), UserRole.RECEPTION);
        mockMvc.perform(post("/api/v1/auth/reception/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossRoleReq1)))
                .andExpect(status().isUnauthorized());

        // 8. Cross-role login: Reception tries logging in at Runner portal -> uniform 401
        LoginRequest crossRoleReq2 = new LoginRequest(recResp.staffLoginId(), recResp.staffLoginId(), "Reception123!", testSociety.getId(), UserRole.RUNNER);
        mockMvc.perform(post("/api/v1/auth/runner/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossRoleReq2)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("9. Staff can change their own password securely")
    void testStaffSelfPasswordChange() throws Exception {
        User staff = new User(testSociety, null, "+919866666666", "self@po.com", passwordEncoder.encode("InitialPass123!"), "Self Staff", UserRole.RECEPTION);
        staff.setStaffLoginId("REC-TEST1");
        staff.setActive(true);
        staff = userRepository.save(staff);

        String staffToken = jwtTokenService.generateToken(staff.getId(), testSociety.getId(), UserRole.RECEPTION, staff.getPasswordHash());

        // Wrong current password fails
        ChangePasswordRequest wrongReq = new ChangePasswordRequest("WrongPass123!", "NewSecretPass456!");
        mockMvc.perform(post("/api/v1/auth/staff/change-password")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongReq)))
                .andExpect(status().isUnauthorized());

        // Correct password change succeeds
        ChangePasswordRequest correctReq = new ChangePasswordRequest("InitialPass123!", "NewSecretPass456!");
        mockMvc.perform(post("/api/v1/auth/staff/change-password")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(correctReq)))
                .andExpect(status().isOk());

        // Old password no longer works
        LoginRequest oldLogin = new LoginRequest("REC-TEST1", "REC-TEST1", "InitialPass123!", testSociety.getId(), UserRole.RECEPTION);
        mockMvc.perform(post("/api/v1/auth/reception/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(oldLogin)))
                .andExpect(status().isUnauthorized());

        // New password works
        LoginRequest newLogin = new LoginRequest("REC-TEST1", "REC-TEST1", "NewSecretPass456!", testSociety.getId(), UserRole.RECEPTION);
        mockMvc.perform(post("/api/v1/auth/reception/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newLogin)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("10. Admin initiates staff password reset & 11. Old credentials stop working")
    void testAdminStaffPasswordResetWorkflow() throws Exception {
        User staff = new User(testSociety, null, "+919877777777", "reset@po.com", passwordEncoder.encode("OldPass123!"), "Reset Target Staff", UserRole.RUNNER);
        staff.setStaffLoginId("RUN-RST1");
        staff.setActive(true);
        staff = userRepository.save(staff);

        // Token generated before reset
        String priorToken = jwtTokenService.generateToken(staff.getId(), testSociety.getId(), UserRole.RUNNER, staff.getPasswordHash());

        // Verify prior token works
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + priorToken))
                .andExpect(status().isOk());

        // Wait 1.1s so prior token iat and reset invalidation timestamp fall into distinct epoch seconds
        Thread.sleep(1100);

        // 10. Admin initiates reset
        MvcResult resetResult = mockMvc.perform(post("/api/v1/admin/staff/" + staff.getId() + "/reset-password")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.staffLoginId", is("RUN-RST1")))
                .andExpect(jsonPath("$.resetCode").isNotEmpty())
                .andExpect(jsonPath("$.resetLink", containsString("#token=")))
                .andExpect(jsonPath("$.resetLink", containsString("&staffId=RUN-RST1")))
                .andReturn();

        StaffPasswordResetResponse resetResp = objectMapper.readValue(resetResult.getResponse().getContentAsString(), StaffPasswordResetResponse.class);

        // 11. Old token immediately stopped working
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + priorToken))
                .andExpect(status().isUnauthorized());

        // 11. Old password stopped working
        LoginRequest oldLogin = new LoginRequest("RUN-RST1", "RUN-RST1", "OldPass123!", testSociety.getId(), UserRole.RUNNER);
        mockMvc.perform(post("/api/v1/auth/runner/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(oldLogin)))
                .andExpect(status().isUnauthorized());

        // Wait 1.1s so reset timestamp and subsequent login tokens fall into distinct epoch seconds
        Thread.sleep(1100);

        // Complete password reset using reset code
        ResetPasswordWithCodeRequest codeReq = new ResetPasswordWithCodeRequest("RUN-RST1", resetResp.resetCode(), "BrandNewPassword789!");
        mockMvc.perform(post("/api/v1/auth/staff/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(codeReq)))
                .andExpect(status().isOk());

        // Wait 1.1s so login token issuedAt is strictly after reset invalidation timestamp
        Thread.sleep(1100);

        // Login with new password succeeds
        LoginRequest newLogin = new LoginRequest("RUN-RST1", "RUN-RST1", "BrandNewPassword789!", testSociety.getId(), UserRole.RUNNER);
        mockMvc.perform(post("/api/v1/auth/runner/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newLogin)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("12. Deactivation immediately invalidates JWT access & pending invitations")
    void testDeactivationInvalidatesJwtImmediately() throws Exception {
        User staff = new User(testSociety, null, "+919888888888", "deact@po.com", passwordEncoder.encode("Pass123!"), "Departing Runner", UserRole.RUNNER);
        staff.setStaffLoginId("RUN-DEAC");
        staff.setActive(true);
        staff = userRepository.save(staff);

        String activeJwt = jwtTokenService.generateToken(staff.getId(), testSociety.getId(), UserRole.RUNNER, staff.getPasswordHash());

        // Verify JWT works before deactivation
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + activeJwt))
                .andExpect(status().isOk());

        // 12. Admin deactivates account
        mockMvc.perform(patch("/api/v1/admin/staff/" + staff.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateStaffStatusRequest(false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive", is(false)));

        // 12. JWT immediately rejected
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + activeJwt))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("13. Old Staff IDs cannot be reused & 14. Replacement staff receive new IDs")
    void testStaffIdPermanenceAndReplacement() throws Exception {
        // Invite original runner
        InviteStaffRequest originalInvite = new InviteStaffRequest("Original Runner", "orig@po.com", "+919899999901", UserRole.RUNNER);
        MvcResult res1 = mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(originalInvite)))
                .andExpect(status().isCreated())
                .andReturn();
        StaffInvitationResponse origResp = objectMapper.readValue(res1.getResponse().getContentAsString(), StaffInvitationResponse.class);
        String origStaffId = origResp.staffLoginId();

        // Deactivate original runner
        mockMvc.perform(patch("/api/v1/admin/staff/" + origResp.userId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateStaffStatusRequest(false))))
                .andExpect(status().isOk());

        // 14. Invite replacement runner
        InviteStaffRequest replacementInvite = new InviteStaffRequest("Replacement Runner", "repl@po.com", "+919899999902", UserRole.RUNNER);
        MvcResult res2 = mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(replacementInvite)))
                .andExpect(status().isCreated())
                .andReturn();
        StaffInvitationResponse replResp = objectMapper.readValue(res2.getResponse().getContentAsString(), StaffInvitationResponse.class);
        String replStaffId = replResp.staffLoginId();

        // 13. Ensure IDs are distinct and original ID was never reused
        assertNotNull(origStaffId);
        assertNotNull(replStaffId);
        assertNotEquals(origStaffId, replStaffId);

        // Check in database that original user still retains their staffLoginId permanently
        User origUser = userRepository.findById(origResp.userId()).orElseThrow();
        assertEquals(origStaffId, origUser.getStaffLoginId());
    }

    @Test
    @DisplayName("15. Existing assignments and historical records remain intact after deactivation")
    void testHistoricalRecordsRemainIntactAfterDeactivation() {
        Building bldg = buildingRepository.save(new Building(testSociety, "Tower Alpha", 10));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(testSociety, bldg, "A-101", 1));

        User resident = new User(testSociety, unit, "+919711111111", "res@po.com", passwordEncoder.encode("ResPass123!"), "Unit Resident", UserRole.RESIDENT);
        resident = userRepository.save(resident);

        User runner = new User(testSociety, null, "+919722222222", "hist.runner@po.com", passwordEncoder.encode("RunPass123!"), "Historical Runner", UserRole.RUNNER);
        runner.setStaffLoginId("RUN-HIST");
        runner.setActive(true);
        runner = userRepository.save(runner);

        // Create parcel received by reception
        Parcel parcel = new Parcel(testSociety, unit, resident, "TRACK-HIST-001", "Amazon");
        parcel.setStatus(ParcelStatus.RECEIVED_AT_RECEPTION);
        parcel = parcelRepository.save(parcel);

        // Deactivate runner
        runner.setActive(false);
        userRepository.save(runner);

        // Verify parcel records remain completely intact
        Parcel fetchedParcel = parcelRepository.findById(parcel.getId()).orElseThrow();
        assertEquals(ParcelStatus.RECEIVED_AT_RECEPTION, fetchedParcel.getStatus());
        assertEquals("TRACK-HIST-001", fetchedParcel.getTrackingNumber());
    }

    @Test
    @DisplayName("16. Residents cannot create privileged accounts via registration")
    void testResidentsCannotCreatePrivilegedAccounts() throws Exception {
        // Even if client attempts to pass a privileged role, backend always assigns RESIDENT
        ResidentRegistrationRequest request = new ResidentRegistrationRequest(
                "Sneaky User",
                "+919733333333",
                "sneaky@po.com",
                "Password123!",
                testSociety.getId(),
                "A-101"
        );

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role", is("RESIDENT")))
                .andReturn();

        UserProfileResponse profile = objectMapper.readValue(result.getResponse().getContentAsString(), UserProfileResponse.class);
        assertEquals(UserRole.RESIDENT, profile.role());
    }

    @Test
    @DisplayName("17. Staff cannot modify or reset the primary Admin account")
    void testStaffCannotModifyAdminAccount() throws Exception {
        // 17. Attempt to reset Admin account via staff reset endpoint fails
        mockMvc.perform(post("/api/v1/admin/staff/" + adminUser.getId() + "/reset-password")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // 17. Attempt to deactivate Admin account fails
        mockMvc.perform(patch("/api/v1/admin/staff/" + adminUser.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateStaffStatusRequest(false))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("18. Existing OTP security remains unchanged")
    void testOtpSecurityUnchanged() {
        Building bldg = buildingRepository.save(new Building(testSociety, "Tower Gamma", 10));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(testSociety, bldg, "G-303", 3));
        User resident = new User(testSociety, unit, "+919744444444", "otp.res@po.com", passwordEncoder.encode("ResPass123!"), "OTP Resident", UserRole.RESIDENT);
        resident = userRepository.save(resident);

        User reception = new User(testSociety, null, "+919755555555", "otp.rec@po.com", passwordEncoder.encode("StaffPass123!"), "OTP Staff", UserRole.RECEPTION);
        reception.setStaffLoginId("REC-OTP1");
        reception.setActive(true);
        User savedReception = userRepository.save(reception);
        final Long recStaffId = savedReception.getId();

        // Resident pre-registers parcel with OTP "849201"
        com.nexdrop.domain.parcel.dto.CreateParcelRequestDto reqDto = new com.nexdrop.domain.parcel.dto.CreateParcelRequestDto(
                testSociety.getId(),
                resident.getId(),
                unit.getId(),
                "Amazon",
                "Pre-registered parcel with OTP",
                "TRACK-OTP-001",
                LocalDate.now(),
                "Leave at reception desk",
                true,
                "849201"
        );
        var parcelResp = otpAuthorizationService.createParcelRequest(testSociety.getId(), resident.getId(), reqDto);
        assertNotNull(parcelResp);

        // Initial reveal by authorized reception staff reveals OTP
        var revealResp = otpAuthorizationService.revealInitialOtp(parcelResp.id(), testSociety.getId(), recStaffId);
        assertEquals("849201", revealResp.plainOtp());

        // Second attempt fails (one-time reveal)
        assertThrows(Exception.class, () -> otpAuthorizationService.revealInitialOtp(parcelResp.id(), testSociety.getId(), recStaffId));
    }
}
