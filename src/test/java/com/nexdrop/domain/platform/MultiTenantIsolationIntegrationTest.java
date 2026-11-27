package com.nexdrop.domain.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.admin.model.InvitationStatus;
import com.nexdrop.domain.admin.model.StaffInvitation;
import com.nexdrop.domain.admin.repository.StaffInvitationRepository;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.platform.dto.SocietyApprovalResponse;
import com.nexdrop.domain.platform.dto.SuspendSocietyRequest;
import com.nexdrop.domain.platform.model.SocietyRegistrationRequest;
import com.nexdrop.domain.platform.repository.SocietyRegistrationRequestRepository;
import com.nexdrop.domain.platform.service.PlatformService;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Building;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.security.auth.AuthService;
import com.nexdrop.security.auth.JwtTokenService;
import com.nexdrop.security.auth.LoginRateLimiter;
import com.nexdrop.security.auth.dto.ActivateAccountRequest;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class MultiTenantIsolationIntegrationTest {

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
    private ParcelRepository parcelRepository;

    @Autowired
    private StaffInvitationRepository staffInvitationRepository;

    @Autowired
    private SocietyRegistrationRequestRepository registrationRequestRepository;

    @Autowired
    private PlatformService platformService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private LoginRateLimiter loginRateLimiter;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        loginRateLimiter.resetAll();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.execute("DELETE FROM platform_audit_logs");
        jdbcTemplate.execute("DELETE FROM staff_invitations");
        jdbcTemplate.execute("DELETE FROM parcels");
        jdbcTemplate.execute("DELETE FROM society_registration_requests");
        jdbcTemplate.execute("DELETE FROM platform_bootstrap");
        jdbcTemplate.execute("DELETE FROM users WHERE role = 'PLATFORM_SUPER_ADMIN'");
    }

    private User createSuperAdmin() {
        User superAdmin = new User(
                null,
                null,
                "+919999900002",
                "superadmin.isolation@nexdrop.internal",
                passwordEncoder.encode("PlatformSuperPass123!"),
                "Platform Root Operator",
                UserRole.PLATFORM_SUPER_ADMIN
        );
        superAdmin.setActive(true);
        return userRepository.save(superAdmin);
    }

    @Test
    @DisplayName("Onboarded Society Admin activates account with single-use token and logs in with ADM-XXXX ID")
    void societyAdmin_ActivationAndLoginFlow() throws Exception {
        User superAdmin = createSuperAdmin();

        // 1. Submit and approve application
        SocietyRegistrationRequest req = registrationRequestRepository.save(new SocietyRegistrationRequest(
                "Orchid Woods HOA", "Hennur Road", "Bengaluru", "Karnataka", "560043",
                "Praveen Kumar", "+919845000001", "praveen@orchidwoods.org", 300, null
        ));

        SocietyApprovalResponse approval = platformService.approveApplication(req.getId(), superAdmin.getId(), "127.0.0.1");
        assertNotNull(approval.adminLoginId());
        assertTrue(approval.adminLoginId().startsWith("ADM-"));

        // 2. Society Admin consumes single-use activation token to set password
        ActivateAccountRequest activateReq = new ActivateAccountRequest(
                approval.activationToken(),
                approval.adminLoginId(),
                "NewSocietyAdminPass123!"
        );

        mockMvc.perform(post("/api/v1/auth/activate-account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(activateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role", equalTo("ADMIN")))
                .andExpect(jsonPath("$.staffLoginId", equalTo(approval.adminLoginId())));

        // 3. Verify user is now active and invitation is marked ACTIVATED
        User activatedAdmin = userRepository.findById(approval.adminUserId()).orElseThrow();
        assertTrue(activatedAdmin.isActive());
        assertTrue(passwordEncoder.matches("NewSocietyAdminPass123!", activatedAdmin.getPasswordHash()));

        String tokenHash = AuthService.hashToken(approval.activationToken());
        StaffInvitation inv = staffInvitationRepository.findByTokenHash(tokenHash).orElseThrow();
        assertEquals(InvitationStatus.ACTIVATED, inv.getStatus());

        // 4. Society Admin logs in at /api/v1/auth/admin/login using ADM-XXXX ID
        LoginRequest loginWithStaffId = new LoginRequest(
                approval.adminLoginId(),
                approval.adminLoginId(),
                "NewSocietyAdminPass123!",
                approval.societyId(),
                UserRole.ADMIN
        );

        mockMvc.perform(post("/api/v1/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginWithStaffId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.user.staffLoginId", equalTo(approval.adminLoginId())))
                .andExpect(jsonPath("$.user.role", equalTo("ADMIN")))
                .andExpect(jsonPath("$.user.societyId", equalTo(approval.societyId().intValue())));
    }

    @Test
    @DisplayName("Cross-tenant isolation: Society Admin A cannot see Society B staff or parcels")
    void crossTenantIsolation_Enforced() throws Exception {
        // Society A setup
        Society societyA = societyRepository.save(new Society("Society Alpha", "SOCA", "100 Indiranagar", "Bengaluru"));
        User adminA = new User(societyA, null, "+919800000001", "admin.a@alpha.org",
                passwordEncoder.encode("Pass123!"), "Admin Alpha", UserRole.ADMIN);
        adminA.setActive(true);
        userRepository.save(adminA);
        String tokenA = jwtTokenService.generateToken(adminA.getId(), societyA.getId(), UserRole.ADMIN, adminA.getPasswordHash());

        // Society B setup
        Society societyB = societyRepository.save(new Society("Society Beta", "SOCB", "200 Koramangala", "Bengaluru"));
        User adminB = new User(societyB, null, "+919800000002", "admin.b@beta.org",
                passwordEncoder.encode("Pass123!"), "Admin Beta", UserRole.ADMIN);
        adminB.setActive(true);
        userRepository.save(adminB);

        // Add reception staff, resident, unit and parcels to Society B
        User staffB = new User(societyB, null, "+919800000003", "reception.b@beta.org",
                passwordEncoder.encode("Pass123!"), "Reception Beta", UserRole.RECEPTION);
        staffB.setActive(true);
        userRepository.save(staffB);

        Building buildingB = buildingRepository.save(new Building(societyB, "Tower B", 10));
        ApartmentUnit unitB = unitRepository.save(new ApartmentUnit(societyB, buildingB, "B-101", 1));

        User residentB = new User(societyB, unitB, "+919800000004", "resident.b@beta.org",
                passwordEncoder.encode("Pass123!"), "Resident Beta", UserRole.RESIDENT);
        residentB.setActive(true);
        userRepository.save(residentB);

        Parcel parcelB = new Parcel(societyB, unitB, residentB, "TRK-BETA-001", "Amazon");
        parcelRepository.save(parcelB);

        // Admin A lists staff -> Should only return Society A staff, NEVER Society B staff
        mockMvc.perform(get("/api/v1/admin/staff")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].fullName", equalTo("Admin Alpha")));

        // Admin A lists parcels -> Should only return Society A parcels (empty), NEVER Society B parcels
        mockMvc.perform(get("/api/v1/admin/parcels")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("Suspended society rejects new logins and immediately invalidates active JWT tokens")
    void suspendedSociety_RejectsLoginsAndActiveTokens() throws Exception {
        User superAdmin = createSuperAdmin();

        Society society = societyRepository.save(new Society("Suspension Test Residences", "STR1", "Whitefield", "Bengaluru"));
        User admin = new User(society, null, "+919800000010", "admin@str.org",
                passwordEncoder.encode("ValidPass123!"), "Society Admin STR", UserRole.ADMIN);
        admin.setActive(true);
        userRepository.save(admin);

        // Generate token before suspension
        String validTokenBeforeSuspension = jwtTokenService.generateToken(admin.getId(), society.getId(), UserRole.ADMIN, admin.getPasswordHash());

        // Verify token works before suspension
        mockMvc.perform(get("/api/v1/admin/staff")
                        .header("Authorization", "Bearer " + validTokenBeforeSuspension))
                .andExpect(status().isOk());

        // Platform Super Admin suspends the society
        platformService.suspendSociety(society.getId(), new SuspendSocietyRequest("Delinquent compliance audit"), superAdmin.getId(), "127.0.0.1");

        // 1. Attempting new login is immediately rejected
        LoginRequest loginAttempt = new LoginRequest(
                admin.getPhoneNumber(),
                admin.getPhoneNumber(),
                "ValidPass123!",
                society.getId(),
                UserRole.ADMIN
        );

        mockMvc.perform(post("/api/v1/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginAttempt)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error", containsString("Forbidden")));

        // 2. Pre-existing JWT token is immediately rejected on any protected endpoint
        mockMvc.perform(get("/api/v1/admin/staff")
                        .header("Authorization", "Bearer " + validTokenBeforeSuspension))
                .andExpect(status().isUnauthorized());

        // 3. Reactivate society
        platformService.reactivateSociety(society.getId(), superAdmin.getId(), "127.0.0.1");

        // 4. New login succeeds after reactivation
        mockMvc.perform(post("/api/v1/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginAttempt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()));
    }
}
