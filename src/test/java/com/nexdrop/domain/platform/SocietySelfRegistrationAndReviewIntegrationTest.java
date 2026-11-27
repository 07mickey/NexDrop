package com.nexdrop.domain.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.platform.dto.PublicSocietyRegistrationRequest;
import com.nexdrop.domain.platform.dto.SocietyRejectionRequest;
import com.nexdrop.domain.platform.dto.SuspendSocietyRequest;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.SocietyStatus;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.security.auth.JwtTokenService;
import com.nexdrop.security.auth.dto.ChangePasswordRequest;
import com.nexdrop.security.auth.dto.LoginRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Random;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class SocietySelfRegistrationAndReviewIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SocietyRepository societyRepository;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private MockMvc mockMvc;

    private User superAdmin;
    private String tokenSuperAdmin;
    private final Random random = new Random();

    private String randomPhoneNumber() {
        return "+919" + String.format("%09d", Math.abs(random.nextInt(1_000_000_000)));
    }

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        String suffix = UUID.randomUUID().toString().substring(0, 6);
        superAdmin = new User(null, null, randomPhoneNumber(), "platform.owner." + suffix + "@nexdrop.internal",
                passwordEncoder.encode("PlatformPass123!"), "Platform Owner", UserRole.PLATFORM_SUPER_ADMIN);
        superAdmin.setActive(true);
        superAdmin = userRepository.save(superAdmin);
        tokenSuperAdmin = jwtTokenService.generateToken(superAdmin.getId(), null, UserRole.PLATFORM_SUPER_ADMIN, superAdmin.getPasswordHash());
    }

    @Test
    @DisplayName("Complete Society Self-Registration, Immediate Admin Login, and Password Change")
    void testSelfRegistrationAndImmediateAdminAccess() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String socName = "Palm Meadows " + suffix;
        String email = "admin." + suffix + "@palmmeadows.org";
        String phone = randomPhoneNumber();

        PublicSocietyRegistrationRequest regReq = new PublicSocietyRegistrationRequest(
                socName,
                "123 Palm Boulevard",
                "Bengaluru",
                "Karnataka",
                "560066",
                "Aarav Mehta",
                phone,
                email,
                240,
                "Modern high-rise with dedicated package room"
        );

        // 1. Submit Public Registration
        MvcResult regResult = mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.societyName").value(socName))
                .andExpect(jsonPath("$.societyStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.adminLoginId", startsWith("ADM-")))
                .andExpect(jsonPath("$.temporaryPassword", notNullValue()))
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andReturn();

        String respJson = regResult.getResponse().getContentAsString();
        var regNode = objectMapper.readTree(respJson);
        String adminStaffId = regNode.get("adminLoginId").asText();
        String tempPassword = regNode.get("temporaryPassword").asText();
        Long societyId = regNode.get("societyId").asLong();

        // Verify DB State
        Society society = societyRepository.findById(societyId).orElseThrow();
        assertEquals(SocietyStatus.PENDING_REVIEW, society.getStatus());
        assertTrue(society.isActive());

        User admin = userRepository.findByStaffLoginId(adminStaffId).orElseThrow();
        assertEquals(UserRole.ADMIN, admin.getRole());
        assertTrue(admin.isMustChangePassword());
        assertTrue(admin.isActive());
        assertTrue(passwordEncoder.matches(tempPassword, admin.getPasswordHash()));

        // 2. Immediate Admin Login with Staff Login ID and Temporary Password (while society is PENDING_REVIEW)
        LoginRequest loginReq = new LoginRequest(adminStaffId, tempPassword, null, UserRole.ADMIN);
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.user.staffLoginId").value(adminStaffId))
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.user.mustChangePassword").value(true))
                .andExpect(jsonPath("$.user.societyStatus").value("PENDING_REVIEW"))
                .andReturn();

        String adminToken = objectMapper.readTree(loginResult.getResponse().getContentAsString()).get("accessToken").asText();

        // 3. Admin Changes Temporary Password
        ChangePasswordRequest changeReq = new ChangePasswordRequest(tempPassword, "PermanentPassword123!");
        mockMvc.perform(post("/api/v1/auth/change-password")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(changeReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));

        User updatedAdmin = userRepository.findById(admin.getId()).orElseThrow();
        assertFalse(updatedAdmin.isMustChangePassword());
        assertTrue(passwordEncoder.matches("PermanentPassword123!", updatedAdmin.getPasswordHash()));

        // 4. Verify login with new permanent password succeeds
        LoginRequest newLoginReq = new LoginRequest(adminStaffId, "PermanentPassword123!", null, UserRole.ADMIN);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newLoginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(false));
    }

    @Test
    @DisplayName("Prevent Duplicate Society Registrations and Duplicate Admin Accounts")
    void testDuplicateRegistrationRejection() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String socName = "Duplicate Test Heights " + suffix;
        String email = "dup." + suffix + "@heights.org";
        String phone = randomPhoneNumber();

        PublicSocietyRegistrationRequest regReq = new PublicSocietyRegistrationRequest(
                socName, "100 Heights Road", "Bengaluru", "Karnataka", "560001",
                "Kavita Nair", phone, email, 100, null
        );

        // First registration succeeds
        mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isCreated());

        // Duplicate Society Name fails
        PublicSocietyRegistrationRequest dupNameReq = new PublicSocietyRegistrationRequest(
                socName, "Different Road", "Bengaluru", "Karnataka", "560001",
                "Different Person", randomPhoneNumber(), "diff." + suffix + "@gmail.com", 50, null
        );
        mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupNameReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("already registered")));

        // Duplicate Admin Email fails
        PublicSocietyRegistrationRequest dupEmailReq = new PublicSocietyRegistrationRequest(
                "Unique Society " + suffix, "Road", "Bengaluru", "Karnataka", "560001",
                "Person", randomPhoneNumber(), email, 50, null
        );
        mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupEmailReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("already exists")));
    }

    @Test
    @DisplayName("Platform Owner Review Workflow: Approve, Suspend, and Reactivate")
    void testPlatformOwnerReviewWorkflow() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        PublicSocietyRegistrationRequest regReq = new PublicSocietyRegistrationRequest(
                "Sovereign Park " + suffix, "500 Park Lane", "Bengaluru", "Karnataka", "560048",
                "Priya Sharma", randomPhoneNumber(), "priya." + suffix + "@sovereign.in", 300, null
        );

        MvcResult regRes = mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isCreated())
                .andReturn();

        var node = objectMapper.readTree(regRes.getResponse().getContentAsString());
        Long societyId = node.get("societyId").asLong();
        String adminStaffId = node.get("adminLoginId").asText();
        String tempPassword = node.get("temporaryPassword").asText();

        // 1. Platform Owner lists societies and sees PENDING_REVIEW
        mockMvc.perform(get("/api/v1/platform/societies?status=PENDING_REVIEW")
                        .header("Authorization", "Bearer " + tokenSuperAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(societyId.intValue())))
                .andExpect(jsonPath("$[?(@.id==" + societyId + ")].status").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$[?(@.id==" + societyId + ")].adminStaffLoginId").value(adminStaffId));

        // 2. Platform Owner Approves the Society
        mockMvc.perform(post("/api/v1/platform/societies/" + societyId + "/approve")
                        .header("Authorization", "Bearer " + tokenSuperAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.isActive").value(true));

        Society approved = societyRepository.findById(societyId).orElseThrow();
        assertEquals(SocietyStatus.APPROVED, approved.getStatus());

        // Admin can still log in without resetting credentials
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(adminStaffId, tempPassword, null, UserRole.ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.societyStatus").value("APPROVED"));

        // 3. Platform Owner Suspends the Society
        SuspendSocietyRequest suspendReq = new SuspendSocietyRequest("Failure to verify society documentation compliance");
        mockMvc.perform(post("/api/v1/platform/societies/" + societyId + "/suspend")
                        .header("Authorization", "Bearer " + tokenSuperAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(suspendReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.isActive").value(false));

        // Login is immediately rejected with Forbidden (403)
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(adminStaffId, tempPassword, null, UserRole.ADMIN))))
                .andExpect(status().isForbidden());

        // 4. Platform Owner Reactivates the Society
        mockMvc.perform(post("/api/v1/platform/societies/" + societyId + "/reactivate")
                        .header("Authorization", "Bearer " + tokenSuperAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.isActive").value(true));

        // Login succeeds again
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(adminStaffId, tempPassword, null, UserRole.ADMIN))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Platform Owner Review Workflow: Rejection with Recorded Reason")
    void testPlatformOwnerRejectionWorkflow() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        PublicSocietyRegistrationRequest regReq = new PublicSocietyRegistrationRequest(
                "Reject Heights " + suffix, "77 Rejection Way", "Bengaluru", "Karnataka", "560099",
                "Vikram Sen", randomPhoneNumber(), "vikram." + suffix + "@reject.org", 80, null
        );

        MvcResult regRes = mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isCreated())
                .andReturn();

        var node = objectMapper.readTree(regRes.getResponse().getContentAsString());
        Long societyId = node.get("societyId").asLong();
        String adminStaffId = node.get("adminLoginId").asText();
        String tempPassword = node.get("temporaryPassword").asText();

        // Platform Owner rejects society with reason
        SocietyRejectionRequest rejectReq = new SocietyRejectionRequest("Incomplete building documentation and unverifiable society identity.");
        mockMvc.perform(post("/api/v1/platform/societies/" + societyId + "/reject")
                        .header("Authorization", "Bearer " + tokenSuperAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rejectReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value(rejectReq.reason()))
                .andExpect(jsonPath("$.isActive").value(false));

        Society rejected = societyRepository.findById(societyId).orElseThrow();
        assertEquals(SocietyStatus.REJECTED, rejected.getStatus());
        assertFalse(rejected.isActive());

        // Login is rejected with explanatory message (403 Forbidden)
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(adminStaffId, tempPassword, null, UserRole.ADMIN))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", containsString("rejected")));
    }
}
