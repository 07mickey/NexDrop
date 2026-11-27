package com.nexdrop.security.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.admin.dto.InviteStaffRequest;
import com.nexdrop.domain.admin.dto.StaffInvitationResponse;
import com.nexdrop.domain.admin.model.StaffInvitation;
import com.nexdrop.domain.admin.repository.StaffInvitationRepository;
import com.nexdrop.domain.admin.repository.SystemBootstrapRepository;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Building;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.security.auth.dto.ActivateAccountRequest;
import com.nexdrop.security.auth.dto.AdminBootstrapRequest;
import com.nexdrop.security.auth.dto.LoginRequest;
import com.nexdrop.security.auth.dto.LoginResponse;
import com.nexdrop.security.auth.dto.ResidentRegistrationRequest;
import com.nexdrop.security.auth.dto.TokenDetailsRequest;
import com.nexdrop.security.auth.dto.UserProfileResponse;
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

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class AccountProvisioningLifecycleIntegrationTest {

    private static final String BOOTSTRAP_SECRET = "nexdrop-operator-bootstrap-token-2026";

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
    private SystemBootstrapRepository systemBootstrapRepository;

    @Autowired
    private StaffInvitationRepository staffInvitationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private Society society;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        loginRateLimiter.resetAll();

        society = societyRepository.save(new Society("Provisioning Test Society", "PROV" + System.nanoTime(), "MG Road", "Bangalore"));
        Building building = buildingRepository.save(new Building(society, "Tower P", 12));
        unitRepository.save(new ApartmentUnit(society, building, "P-401", 4));
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.execute("DELETE FROM staff_invitations");
        jdbcTemplate.execute("DELETE FROM account_audit_logs");
        jdbcTemplate.execute("DELETE FROM system_bootstrap");
        jdbcTemplate.execute("DELETE FROM notifications");
        jdbcTemplate.execute("DELETE FROM parcel_history");
        jdbcTemplate.execute("DELETE FROM booking_parcels");
        jdbcTemplate.execute("DELETE FROM delivery_assignments");
        jdbcTemplate.execute("DELETE FROM handover_otps");
        jdbcTemplate.execute("DELETE FROM delivery_attempts");
        jdbcTemplate.execute("DELETE FROM delivery_bookings");
        jdbcTemplate.execute("DELETE FROM delivery_slots");
        jdbcTemplate.execute("DELETE FROM parcels");
        jdbcTemplate.execute("DELETE FROM users");
        jdbcTemplate.execute("DELETE FROM apartment_units");
        jdbcTemplate.execute("DELETE FROM buildings");
        jdbcTemplate.execute("DELETE FROM societies");
    }

    // -------------------------------------------------------------------------
    // 1 & 2 & 3. INITIAL ADMIN BOOTSTRAP LIFECYCLE
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("1. First administrator can be securely provisioned with valid operator secret")
    void firstAdmin_canBeSecurelyProvisioned() throws Exception {
        AdminBootstrapRequest req = new AdminBootstrapRequest(
                "Initial Super Admin",
                "+919900000001",
                "admin@first.com",
                "RootAdminPass123!",
                society.getId(),
                null
        );

        mockMvc.perform(post("/api/v1/auth/bootstrap/admin")
                        .header("X-Bootstrap-Secret", BOOTSTRAP_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.phoneNumber").value("+919900000001"));

        // Verify database state
        assertTrue(systemBootstrapRepository.existsByBootstrapKeyAndIsCompletedTrue("INITIAL_ADMIN"));
        assertEquals(1, userRepository.countByRole(UserRole.ADMIN));
    }

    @Test
    @DisplayName("2. First administrator cannot be provisioned twice (fails with 403 Forbidden)")
    void firstAdmin_cannotBeProvisionedTwice() throws Exception {
        AdminBootstrapRequest req1 = new AdminBootstrapRequest(
                "First Admin",
                "+919900000002",
                "admin1@test.com",
                "AdminPass123!",
                society.getId(),
                null
        );

        // Step 1: Successful initial bootstrap
        mockMvc.perform(post("/api/v1/auth/bootstrap/admin")
                        .header("X-Bootstrap-Secret", BOOTSTRAP_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isCreated());

        // Step 2: Attempt second bootstrap with same or different admin
        AdminBootstrapRequest req2 = new AdminBootstrapRequest(
                "Second Admin Imposter",
                "+919900000003",
                "admin2@test.com",
                "AdminPass123!",
                society.getId(),
                null
        );

        mockMvc.perform(post("/api/v1/auth/bootstrap/admin")
                        .header("X-Bootstrap-Secret", BOOTSTRAP_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("permanently closed")));
    }

    @Test
    @DisplayName("3. Bootstrap cannot reopen even after the administrator user is deleted")
    void bootstrap_cannotReopenAfterAdminDeletion() throws Exception {
        AdminBootstrapRequest req = new AdminBootstrapRequest(
                "Doomed Admin",
                "+919900000004",
                "admin.doomed@test.com",
                "AdminPass123!",
                society.getId(),
                null
        );

        mockMvc.perform(post("/api/v1/auth/bootstrap/admin")
                        .header("X-Bootstrap-Secret", BOOTSTRAP_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());

        // Simulate admin user deletion in database
        jdbcTemplate.execute("UPDATE system_bootstrap SET admin_user_id = NULL");
        jdbcTemplate.execute("DELETE FROM users WHERE phone_number = '+919900000004'");
        assertEquals(0, userRepository.countByRole(UserRole.ADMIN));

        // Attempting bootstrap again MUST still be permanently locked by system_bootstrap table!
        AdminBootstrapRequest reqNew = new AdminBootstrapRequest(
                "Sneaky New Admin",
                "+919900000005",
                "admin.sneaky@test.com",
                "AdminPass123!",
                society.getId(),
                null
        );

        mockMvc.perform(post("/api/v1/auth/bootstrap/admin")
                        .header("X-Bootstrap-Secret", BOOTSTRAP_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reqNew)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("permanently closed")));
    }

    // -------------------------------------------------------------------------
    // 4 & 5. ADMIN CAN CREATE RECEPTIONIST AND RUNNER INVITATIONS
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("4 & 5. Admin can create receptionist and runner invitations with single-use tokens")
    void admin_canCreateStaffInvitations() throws Exception {
        User admin = createActiveUser("+919900000010", "Admin Owner", UserRole.ADMIN);
        String adminToken = jwtTokenService.generateToken(admin.getId(), society.getId(), UserRole.ADMIN, admin.getPasswordHash());

        // 4. Create Receptionist Invitation
        InviteStaffRequest recReq = new InviteStaffRequest(
                "Priya Sharma",
                "priya@po.com",
                "+919900000011",
                UserRole.RECEPTION
        );

        MvcResult recResult = mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(recReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("RECEPTION"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.activationToken", notNullValue()))
                .andExpect(jsonPath("$.activationLink", containsString("/activate-account#token=")))
                .andReturn();

        StaffInvitationResponse recResp = objectMapper.readValue(
                recResult.getResponse().getContentAsString(), StaffInvitationResponse.class);

        // Verify unactivated user created with isActive = false
        User unactivatedReception = userRepository.findById(recResp.userId()).orElseThrow();
        assertFalse(unactivatedReception.isActive());
        assertEquals(UserRole.RECEPTION, unactivatedReception.getRole());

        // 5. Create Runner Invitation
        InviteStaffRequest runReq = new InviteStaffRequest(
                "Anand Verma",
                "anand@po.com",
                "+919900000012",
                UserRole.RUNNER
        );

        mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(runReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("RUNNER"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.activationToken", notNullValue()));
    }

    // -------------------------------------------------------------------------
    // 6. VALID INVITATIONS ACTIVATE THE CORRECT ROLE
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("6. Valid invitation activates user, establishes password, and enables role login")
    void validInvitation_activatesCorrectRole() throws Exception {
        User admin = createActiveUser("+919900000020", "Admin", UserRole.ADMIN);
        String adminToken = jwtTokenService.generateToken(admin.getId(), society.getId(), UserRole.ADMIN, admin.getPasswordHash());

        // Admin invites runner
        InviteStaffRequest req = new InviteStaffRequest("Karan Singh", "karan@po.com", "+919900000021", UserRole.RUNNER);
        MvcResult inviteResult = mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        StaffInvitationResponse inviteResp = objectMapper.readValue(
                inviteResult.getResponse().getContentAsString(), StaffInvitationResponse.class);
        String rawToken = inviteResp.activationToken();

        // Invitee inspects invitation details via POST body (safe public view, prevents URL/access-log token leakage)
        TokenDetailsRequest tokenReq = new TokenDetailsRequest(rawToken);
        mockMvc.perform(post("/api/v1/auth/invitation-details")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tokenReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Karan Singh"))
                .andExpect(jsonPath("$.role").value("RUNNER"))
                .andExpect(jsonPath("$.societyName").value("Provisioning Test Society"));

        // Invitee sets password and activates
        ActivateAccountRequest actReq = new ActivateAccountRequest(rawToken, "KaranRunnerPass123!");
        mockMvc.perform(post("/api/v1/auth/activate-account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(actReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RUNNER"));

        // Verify account is now active in DB
        User activatedRunner = userRepository.findById(inviteResp.userId()).orElseThrow();
        assertTrue(activatedRunner.isActive());

        // Verify runner can now log in via runner portal
        LoginRequest loginReq = new LoginRequest("+919900000021", "KaranRunnerPass123!", society.getId());
        mockMvc.perform(post("/api/v1/auth/runner/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()));
    }

    // -------------------------------------------------------------------------
    // 7. EXPIRED AND REUSED INVITATIONS ARE REJECTED
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("7. Reused and expired invitations are strictly rejected")
    void expiredAndReusedInvitations_areRejected() throws Exception {
        User admin = createActiveUser("+919900000030", "Admin", UserRole.ADMIN);
        String adminToken = jwtTokenService.generateToken(admin.getId(), society.getId(), UserRole.ADMIN, admin.getPasswordHash());

        // Create invitation
        InviteStaffRequest req = new InviteStaffRequest("Test Staff", "staff@po.com", "+919900000031", UserRole.RECEPTION);
        MvcResult inviteResult = mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andReturn();
        StaffInvitationResponse inviteResp = objectMapper.readValue(
                inviteResult.getResponse().getContentAsString(), StaffInvitationResponse.class);
        String rawToken = inviteResp.activationToken();

        // Consume invitation first time
        ActivateAccountRequest actReq = new ActivateAccountRequest(rawToken, "StaffPass123!");
        mockMvc.perform(post("/api/v1/auth/activate-account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(actReq)))
                .andExpect(status().isOk());

        // Reusing the same token MUST fail!
        mockMvc.perform(post("/api/v1/auth/activate-account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(actReq)))
                .andExpect(status().isBadRequest());

        // Create second invitation and expire it
        InviteStaffRequest req2 = new InviteStaffRequest("Expired Staff", "expired@po.com", "+919900000032", UserRole.RUNNER);
        MvcResult inviteResult2 = mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andReturn();
        StaffInvitationResponse inviteResp2 = objectMapper.readValue(
                inviteResult2.getResponse().getContentAsString(), StaffInvitationResponse.class);
        String expiredToken = inviteResp2.activationToken();

        // Manually set expiration in past
        StaffInvitation invEntity = staffInvitationRepository.findById(inviteResp2.id()).orElseThrow();
        invEntity.setExpiresAt(LocalDateTime.now().minusHours(1));
        staffInvitationRepository.save(invEntity);

        // Attempting activation on expired token MUST fail
        ActivateAccountRequest actReqExpired = new ActivateAccountRequest(expiredToken, "NewPass123!");
        mockMvc.perform(post("/api/v1/auth/activate-account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(actReqExpired)))
                .andExpect(status().isBadRequest());
    }

    // -------------------------------------------------------------------------
    // 8. RESIDENTS CANNOT CREATE STAFF OR ADMIN ACCOUNTS
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("8. Residents cannot invite staff or access administrative provisioning")
    void residents_cannotCreateStaffOrAdminAccounts() throws Exception {
        User resident = createActiveUser("+919900000040", "Resident User", UserRole.RESIDENT);
        String resToken = jwtTokenService.generateToken(resident.getId(), society.getId(), UserRole.RESIDENT, resident.getPasswordHash());

        InviteStaffRequest req = new InviteStaffRequest("Hacker", "hacker@test.com", "+919900000041", UserRole.ADMIN);

        mockMvc.perform(post("/api/v1/admin/staff/invite")
                        .header("Authorization", "Bearer " + resToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    // -------------------------------------------------------------------------
    // 9. INCORRECT-ROLE LOGIN ATTEMPTS ARE REJECTED
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("9. Cross-role login attempts are rejected with uniform 401 Unauthorized without disclosing role")
    void incorrectRoleLoginAttempts_areRejected() throws Exception {
        createActiveUser("+919900000050", "Resident User", UserRole.RESIDENT);

        // Resident attempting Reception Login portal &rarr; returns uniform 401 Unauthorized
        LoginRequest req = new LoginRequest("+919900000050", "TestPass123!", society.getId());
        mockMvc.perform(post("/api/v1/auth/reception/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", containsString("Invalid phone number or password")));
    }

    // -------------------------------------------------------------------------
    // 10. DEACTIVATED ACCOUNTS CANNOT LOG IN OR USE TOKENS
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("10. Deactivated accounts cannot log in and existing JWTs are rejected")
    void deactivatedAccounts_cannotLogIn() throws Exception {
        User admin = createActiveUser("+919900000060", "Admin", UserRole.ADMIN);
        User runner = createActiveUser("+919900000061", "Runner Active", UserRole.RUNNER);

        String adminToken = jwtTokenService.generateToken(admin.getId(), society.getId(), UserRole.ADMIN, admin.getPasswordHash());
        String runnerToken = jwtTokenService.generateToken(runner.getId(), society.getId(), UserRole.RUNNER, runner.getPasswordHash());

        // Deactivate runner via explicit idempotent status endpoint
        com.nexdrop.domain.admin.dto.UpdateStaffStatusRequest statusReq =
                new com.nexdrop.domain.admin.dto.UpdateStaffStatusRequest(false);
        mockMvc.perform(patch("/api/v1/admin/staff/" + runner.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));

        // Idempotency check: repeated deactivation request produces identical state without error
        mockMvc.perform(patch("/api/v1/admin/staff/" + runner.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));

        // Runner attempts login
        LoginRequest req = new LoginRequest("+919900000061", "TestPass123!", society.getId());
        mockMvc.perform(post("/api/v1/auth/runner/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("inactive")));

        // Runner attempts API call with old token &rarr; JwtAuthenticationFilter rejects inactive user
        mockMvc.perform(get("/api/v1/runner/deliveries")
                        .header("Authorization", "Bearer " + runnerToken))
                .andExpect(status().isUnauthorized());
    }

    // -------------------------------------------------------------------------
    // 11. DIRECT API REQUESTS CANNOT BYPASS ROLE RESTRICTIONS
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("11. Direct API requests cannot bypass role restrictions")
    void directApiRequests_cannotBypassRoleRestrictions() throws Exception {
        User resident = createActiveUser("+919900000070", "Resident User", UserRole.RESIDENT);
        String resToken = jwtTokenService.generateToken(resident.getId(), society.getId(), UserRole.RESIDENT, resident.getPasswordHash());

        // Resident directly calling admin stats API
        mockMvc.perform(get("/api/v1/admin/dashboard/stats")
                        .header("Authorization", "Bearer " + resToken))
                .andExpect(status().isForbidden());

        // Resident directly calling staff invitation list
        mockMvc.perform(get("/api/v1/admin/staff/invitations")
                        .header("Authorization", "Bearer " + resToken))
                .andExpect(status().isForbidden());
    }

    // -------------------------------------------------------------------------
    // 12. RESIDENT REGISTRATION ASSIGNS RESIDENT ROLE
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("12. Resident registration always assigns RESIDENT role and allows subsequent login")
    void residentRegistration_assignsResidentRoleAndSucceeds() throws Exception {
        ResidentRegistrationRequest req = new ResidentRegistrationRequest(
                "Anita Desai",
                "+919900000080",
                "anita@po.com",
                "AnitaPass123!",
                society.getId(),
                "P-401"
        );

        MvcResult regResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("RESIDENT"))
                .andExpect(jsonPath("$.fullName").value("Anita Desai"))
                .andExpect(jsonPath("$.unitVerified").value(false))
                .andReturn();

        UserProfileResponse regProfile = objectMapper.readValue(
                regResult.getResponse().getContentAsString(), UserProfileResponse.class);

        // Resident logs in
        LoginRequest loginReq = new LoginRequest("+919900000080", "AnitaPass123!", society.getId());
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/resident/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andReturn();

        LoginResponse loginResp = objectMapper.readValue(
                loginResult.getResponse().getContentAsString(), LoginResponse.class);
        String anitaToken = loginResp.accessToken();

        // 13. Unverified resident parcel access is strictly denied
        mockMvc.perform(get("/api/v1/parcels/resident")
                        .header("Authorization", "Bearer " + anitaToken))
                .andExpect(status().isForbidden());

        // Admin verifies resident unit
        User admin = createActiveUser("+919900000081", "Admin Verifier", UserRole.ADMIN);
        String adminToken = jwtTokenService.generateToken(admin.getId(), society.getId(), UserRole.ADMIN, admin.getPasswordHash());

        com.nexdrop.domain.admin.dto.VerifyResidentUnitRequest verifyReq =
                new com.nexdrop.domain.admin.dto.VerifyResidentUnitRequest(true);
        mockMvc.perform(patch("/api/v1/admin/residents/" + regProfile.id() + "/verify-unit")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unitVerified").value(true));

        // Now verified resident can access parcel operations
        mockMvc.perform(get("/api/v1/parcels/resident")
                        .header("Authorization", "Bearer " + anitaToken))
                .andExpect(status().isOk());
    }

    private User createActiveUser(String phone, String name, UserRole role) {
        User u = new User(society, null, phone, phone + "@po.com", passwordEncoder.encode("TestPass123!"), name, role);
        u.setActive(true);
        return userRepository.save(u);
    }
}
