package com.nexdrop.domain.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.admin.model.InvitationStatus;
import com.nexdrop.domain.admin.model.StaffInvitation;
import com.nexdrop.domain.admin.repository.StaffInvitationRepository;
import com.nexdrop.domain.platform.dto.*;
import com.nexdrop.domain.platform.model.PlatformAuditLog;
import com.nexdrop.domain.platform.model.RegistrationRequestStatus;
import com.nexdrop.domain.platform.model.SocietyRegistrationRequest;
import com.nexdrop.domain.platform.repository.PlatformAuditLogRepository;
import com.nexdrop.domain.platform.repository.AdminPasswordRequestRepository;
import com.nexdrop.domain.platform.repository.PlatformBootstrapRepository;
import com.nexdrop.domain.platform.repository.SocietyRegistrationRequestRepository;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.security.auth.AuthService;
import com.nexdrop.security.auth.JwtTokenService;
import com.nexdrop.security.auth.LoginRateLimiter;
import com.nexdrop.security.auth.dto.LoginRequest;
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

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class PlatformSuperAdminIntegrationTest {

    private static final String PLATFORM_BOOTSTRAP_SECRET = "nexdrop-platform-superadmin-secret-2026";

    @Autowired
    private WebApplicationContext webApplicationContext;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SocietyRepository societyRepository;

    @Autowired
    private StaffInvitationRepository staffInvitationRepository;

    @Autowired
    private SocietyRegistrationRequestRepository registrationRequestRepository;

    @Autowired
    private PlatformAuditLogRepository platformAuditLogRepository;

    @Autowired
    private AdminPasswordRequestRepository adminPasswordRequestRepository;

    @Autowired
    private PlatformBootstrapRepository platformBootstrapRepository;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LoginRateLimiter loginRateLimiter;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        tearDown();
        mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        loginRateLimiter.resetAll();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.execute("DELETE FROM admin_password_requests");
        jdbcTemplate.execute("DELETE FROM platform_audit_logs");
        jdbcTemplate.execute("DELETE FROM staff_invitations");
        jdbcTemplate.execute("DELETE FROM society_registration_requests");
        jdbcTemplate.execute("DELETE FROM platform_bootstrap");
        jdbcTemplate.execute("DELETE FROM users WHERE staff_login_id = 'ADM-PWQ1'");
        jdbcTemplate.execute("DELETE FROM societies WHERE code = 'PWQ1'");
        jdbcTemplate.execute("DELETE FROM users WHERE role = 'PLATFORM_SUPER_ADMIN'");
    }

    private User bootstrapSuperAdminDirectly() {
        User superAdmin = new User(
                null,
                null,
                "+919999900001",
                "root.superadmin@nexdrop.internal",
                passwordEncoder.encode("PlatformSuperPass123!"),
                "NexDrop Platform Operator",
                UserRole.PLATFORM_SUPER_ADMIN
        );
        superAdmin.setActive(true);
        return userRepository.save(superAdmin);
    }

    private String getSuperAdminToken(User superAdmin) {
        return jwtTokenService.generateToken(superAdmin.getId(), null, UserRole.PLATFORM_SUPER_ADMIN, superAdmin.getPasswordHash());
    }

    @Test
    @DisplayName("Controlled Platform Super Admin bootstrap provisions global operator and locks re-bootstrap permanently")
    void platformSuperAdmin_BootstrapAndLock() throws Exception {
        PlatformBootstrapRequest request = new PlatformBootstrapRequest(
                "operator.lead@nexdrop.internal",
                "+919876500001",
                "Chief Security Officer",
                "SuperRootPass123!"
        );

        // 1. Initial bootstrap succeeds with correct header secret
        mockMvc.perform(post("/api/v1/auth/bootstrap/platform-super-admin")
                        .header("X-Platform-Bootstrap-Secret", PLATFORM_BOOTSTRAP_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.email", equalTo("operator.lead@nexdrop.internal")))
                .andExpect(jsonPath("$.role", equalTo("PLATFORM_SUPER_ADMIN")))
                .andExpect(jsonPath("$.societyId", nullValue()));

        // 2. Database records lock and audit trail
        assertTrue(platformBootstrapRepository.existsByIsCompletedTrue());
        List<PlatformAuditLog> logs = platformAuditLogRepository.findAll();
        assertFalse(logs.isEmpty());
        assertTrue(logs.stream().anyMatch(l -> "PLATFORM_SUPER_ADMIN_BOOTSTRAPPED".equals(l.getAction())));

        // 3. Second bootstrap attempt is permanently forbidden
        mockMvc.perform(post("/api/v1/auth/bootstrap/platform-super-admin")
                        .header("X-Platform-Bootstrap-Secret", PLATFORM_BOOTSTRAP_SECRET)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Platform Super Admin login authenticates successfully while rejecting non-platform roles")
    void platformLogin_RoleEnforcement() throws Exception {
        User superAdmin = bootstrapSuperAdminDirectly();

        // 1. Super Admin logs in successfully
        LoginRequest validLogin = new LoginRequest(
                superAdmin.getEmail(),
                superAdmin.getEmail(),
                "PlatformSuperPass123!",
                null,
                UserRole.PLATFORM_SUPER_ADMIN
        );

        mockMvc.perform(post("/api/v1/auth/platform/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validLogin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.user.role", equalTo("PLATFORM_SUPER_ADMIN")));

        // 2. A normal Society Admin attempting to log in through /auth/platform/login is rejected
        Society society = societyRepository.save(new Society("Test Gated Apt", "TGA1", "Ring Rd", "Bengaluru"));
        User societyAdmin = new User(society, null, "+919400000004", "admin@tga.org",
                passwordEncoder.encode("AdminPass123!"), "Society Admin", UserRole.ADMIN);
        societyAdmin.setActive(true);
        userRepository.save(societyAdmin);

        LoginRequest invalidRoleLogin = new LoginRequest(
                societyAdmin.getEmail(),
                societyAdmin.getEmail(),
                "AdminPass123!",
                null,
                UserRole.ADMIN
        );

        mockMvc.perform(post("/api/v1/auth/platform/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRoleLogin)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error", containsString("Unauthorized")));
    }

    @Test
    @DisplayName("Society Admin can request help and only Platform Owner can issue the existing reset invitation")
    void adminPasswordRequest_IssuesOwnerControlledSingleUseReset() throws Exception {
        User superAdmin = bootstrapSuperAdminDirectly();
        String ownerToken = getSuperAdminToken(superAdmin);
        Society society = societyRepository.save(new Society("Password Request Society", "PWQ1", "Ring Rd", "Bengaluru"));
        User admin = new User(society, null, "+919400009001", "admin@pwq1.test",
                passwordEncoder.encode("InitialAdminPass123!"), "Password Request Admin", UserRole.ADMIN);
        admin.setStaffLoginId("ADM-PWQ1");
        admin.setActive(true);
        admin = userRepository.save(admin);

        SubmitAdminPasswordRequest payload = new SubmitAdminPasswordRequest("ADM-PWQ1", "I cannot access my account");
        String response = mockMvc.perform(post("/api/v1/public/admin-password-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message", equalTo(AdminPasswordRequestSubmittedResponse.GENERIC_MESSAGE)))
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(post("/api/v1/public/admin-password-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isAccepted());
        assertEquals(1, adminPasswordRequestRepository.count(), "Repeat submissions should not create duplicate open requests");

        mockMvc.perform(post("/api/v1/public/admin-password-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitAdminPasswordRequest("ADM-NOMATCH", "I cannot access my account"))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message", equalTo(objectMapper.readTree(response).get("message").asText())));

        mockMvc.perform(get("/api/v1/platform/admin-password-requests"))
                .andExpect(status().isUnauthorized());

        MvcResult result = mockMvc.perform(get("/api/v1/platform/admin-password-requests")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].staffLoginId", equalTo("ADM-PWQ1")))
                .andExpect(jsonPath("$[0].status", equalTo("PENDING")))
                .andReturn();
        Long requestId = objectMapper.readTree(result.getResponse().getContentAsString()).get(0).get("id").asLong();

        String adminToken = jwtTokenService.generateToken(admin.getId(), society.getId(), UserRole.ADMIN, admin.getPasswordHash());
        mockMvc.perform(post("/api/v1/platform/admin-password-requests/" + requestId + "/issue-reset")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        assertEquals("PENDING", adminPasswordRequestRepository.findById(requestId).orElseThrow().getStatus().name());

        MvcResult issued = mockMvc.perform(post("/api/v1/platform/admin-password-requests/" + requestId + "/issue-reset")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status", equalTo("RESET_ISSUED")))
                .andExpect(jsonPath("$.reset.resetCode", not(emptyOrNullString())))
                .andExpect(jsonPath("$.reset.resetLink", containsString("activate-account.html#token=")))
                .andReturn();
        SocietyAdminResetResponse reset = objectMapper.readTree(issued.getResponse().getContentAsString())
                .get("reset").traverse(objectMapper).readValueAs(SocietyAdminResetResponse.class);
        assertNotNull(reset.resetCode());
        assertTrue(staffInvitationRepository.findByUserId(admin.getId()).stream()
                .anyMatch(invitation -> invitation.getStatus() == InvitationStatus.PENDING
                        && invitation.getInvitationType().name().equals("PASSWORD_RESET")));
        assertTrue(passwordEncoder.matches("InitialAdminPass123!", userRepository.findById(admin.getId()).orElseThrow().getPasswordHash()));
        assertFalse(reset.resetLink().contains("InitialAdminPass123!"));
    }

    @Test
    @DisplayName("Platform Owner can reject a password assistance request with an audit reason")
    void adminPasswordRequest_CanBeRejectedWithReason() throws Exception {
        User superAdmin = bootstrapSuperAdminDirectly();
        String ownerToken = getSuperAdminToken(superAdmin);
        Society society = societyRepository.save(new Society("Password Request Society", "PWQ1", "Ring Rd", "Bengaluru"));
        User admin = new User(society, null, "+919400009001", "admin@pwq1.test",
                passwordEncoder.encode("InitialAdminPass123!"), "Password Request Admin", UserRole.ADMIN);
        admin.setStaffLoginId("ADM-PWQ1");
        userRepository.save(admin);

        mockMvc.perform(post("/api/v1/public/admin-password-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SubmitAdminPasswordRequest("ADM-PWQ1", null))))
                .andExpect(status().isAccepted());
        Long requestId = adminPasswordRequestRepository.findAll().get(0).getId();

        mockMvc.perform(post("/api/v1/platform/admin-password-requests/" + requestId + "/reject")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RejectAdminPasswordRequest("Identity could not be verified"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status", equalTo("REJECTED")))
                .andExpect(jsonPath("$.request.rejectionReason", equalTo("Identity could not be verified")))
                .andExpect(jsonPath("$.reset", nullValue()));
    }

    @Test
    @DisplayName("Super Admin approves society application: creates society, generates ADM-XXXX ID and activation token")
    void approveSocietyApplication_GeneratesSocietyAndCredentials() throws Exception {
        User superAdmin = bootstrapSuperAdminDirectly();
        String token = getSuperAdminToken(superAdmin);

        SocietyRegistrationRequest application = new SocietyRegistrationRequest(
                "Salarpuria Sattva Greenage",
                "Hosur Road, Bommanahalli",
                "Bengaluru",
                "Karnataka",
                "560068",
                "Venkatesh Rao",
                "+919876543210",
                "v.rao@greenage-hoa.org",
                800,
                "Multi-phase community"
        );
        SocietyRegistrationRequest savedApp = registrationRequestRepository.save(application);

        // Super Admin approves the onboarding request
        MvcResult result = mockMvc.perform(post("/api/v1/platform/society-requests/" + savedApp.getId() + "/approve")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.societyId", notNullValue()))
                .andExpect(jsonPath("$.societyName", equalTo("Salarpuria Sattva Greenage")))
                .andExpect(jsonPath("$.adminLoginId", startsWith("ADM-")))
                .andExpect(jsonPath("$.activationToken", notNullValue()))
                .andExpect(jsonPath("$.activationLink", containsString("activate-account")))
                .andReturn();

        SocietyApprovalResponse approval = objectMapper.readValue(result.getResponse().getContentAsString(), SocietyApprovalResponse.class);

        // 1. Verify Society created and active
        Society createdSoc = societyRepository.findById(approval.societyId()).orElseThrow();
        assertEquals("Salarpuria Sattva Greenage", createdSoc.getName());
        assertTrue(createdSoc.isActive());

        // 2. Verify Application transitioned to APPROVED
        SocietyRegistrationRequest updatedApp = registrationRequestRepository.findById(savedApp.getId()).orElseThrow();
        assertEquals(RegistrationRequestStatus.APPROVED, updatedApp.getStatus());
        assertEquals(createdSoc.getId(), updatedApp.getCreatedSociety().getId());
        assertEquals(superAdmin.getId(), updatedApp.getReviewedBy().getId());

        // 3. Verify Society Admin user created with ADM-XXXX ID and active provisional status
        User createdAdmin = userRepository.findById(approval.adminUserId()).orElseThrow();
        assertEquals(UserRole.ADMIN, createdAdmin.getRole());
        assertTrue(createdAdmin.isActive());
        assertEquals(approval.adminLoginId(), createdAdmin.getStaffLoginId());
        assertEquals("v.rao@greenage-hoa.org", createdAdmin.getEmail());

        // 4. Verify single-use StaffInvitation created
        String tokenHash = AuthService.hashToken(approval.activationToken());
        StaffInvitation invitation = staffInvitationRepository.findByTokenHash(tokenHash).orElseThrow();
        assertEquals(InvitationStatus.PENDING, invitation.getStatus());
        assertEquals(approval.adminLoginId(), invitation.getStaffLoginId());
        assertEquals(UserRole.ADMIN, invitation.getRole());

        // 5. Verify Platform Audit Log recorded
        List<PlatformAuditLog> auditLogs = platformAuditLogRepository.findAll();
        assertTrue(auditLogs.stream().anyMatch(l -> "SOCIETY_APPLICATION_APPROVED".equals(l.getAction())));
    }

    @Test
    @DisplayName("Super Admin rejects society application with mandatory reason")
    void rejectSocietyApplication_WithReason() throws Exception {
        User superAdmin = bootstrapSuperAdminDirectly();
        String token = getSuperAdminToken(superAdmin);

        SocietyRegistrationRequest application = new SocietyRegistrationRequest(
                "Incomplete Application Heights",
                "Unknown Road",
                "Bengaluru",
                "Karnataka",
                "560001",
                "Fake Applicant",
                "+919876543999",
                "fake@applicant.org",
                50,
                null
        );
        SocietyRegistrationRequest savedApp = registrationRequestRepository.save(application);

        SocietyRejectionRequest rejection = new SocietyRejectionRequest(
                "Unable to verify society representative identity and gated community registration documents."
        );

        mockMvc.perform(post("/api/v1/platform/society-requests/" + savedApp.getId() + "/reject")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rejection)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", equalTo("REJECTED")))
                .andExpect(jsonPath("$.rejectionReason", containsString("Unable to verify")));

        SocietyRegistrationRequest updated = registrationRequestRepository.findById(savedApp.getId()).orElseThrow();
        assertEquals(RegistrationRequestStatus.REJECTED, updated.getStatus());
        assertEquals(superAdmin.getId(), updated.getReviewedBy().getId());
        assertNotNull(updated.getRejectionReason());

        // Verify Platform Audit Log
        assertTrue(platformAuditLogRepository.findAll().stream().anyMatch(l -> "SOCIETY_APPLICATION_REJECTED".equals(l.getAction())));
    }

    @Test
    @DisplayName("Super Admin suspends and reactivates a society with compliance auditing")
    void suspendAndReactivateSociety() throws Exception {
        User superAdmin = bootstrapSuperAdminDirectly();
        String token = getSuperAdminToken(superAdmin);

        Society society = societyRepository.save(new Society("Prestige Oasis Complex", "POC1", "Yelahanka", "Bengaluru"));
        assertTrue(society.isActive());

        // 1. Suspend Society
        SuspendSocietyRequest suspendReq = new SuspendSocietyRequest("Annual compliance audit violation and unverified staff.");
        mockMvc.perform(post("/api/v1/platform/societies/" + society.getId() + "/suspend")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(suspendReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive", equalTo(false)))
                .andExpect(jsonPath("$.suspensionReason", containsString("compliance audit violation")));

        Society suspendedSoc = societyRepository.findById(society.getId()).orElseThrow();
        assertFalse(suspendedSoc.isActive());
        assertNotNull(suspendedSoc.getSuspensionReason());
        assertNotNull(suspendedSoc.getSuspendedAt());

        // 2. Reactivate Society
        mockMvc.perform(post("/api/v1/platform/societies/" + society.getId() + "/reactivate")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive", equalTo(true)))
                .andExpect(jsonPath("$.suspensionReason", nullValue()));

        Society reactivatedSoc = societyRepository.findById(society.getId()).orElseThrow();
        assertTrue(reactivatedSoc.isActive());
        assertNull(reactivatedSoc.getSuspensionReason());
    }
}
