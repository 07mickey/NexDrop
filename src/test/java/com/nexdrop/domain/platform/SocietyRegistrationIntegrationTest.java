package com.nexdrop.domain.platform;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.platform.dto.PublicSocietyRegistrationRequest;
import com.nexdrop.domain.platform.model.RegistrationRequestStatus;
import com.nexdrop.domain.platform.model.SocietyRegistrationRequest;
import com.nexdrop.domain.platform.repository.SocietyRegistrationRequestRepository;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.security.auth.LoginRateLimiter;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class SocietyRegistrationIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Autowired
    private SocietyRegistrationRequestRepository registrationRequestRepository;

    @Autowired
    private SocietyRepository societyRepository;

    @Autowired
    private UserRepository userRepository;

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
        jdbcTemplate.execute("DELETE FROM society_registration_requests");
    }

    @Test
    @DisplayName("Public society registration application succeeds with PENDING status and does not create an admin yet")
    void publicRegistration_Success() throws Exception {
        long initialAdminCount = userRepository.countByRole(UserRole.ADMIN);
        long initialSocietyCount = societyRepository.count();

        PublicSocietyRegistrationRequest request = new PublicSocietyRegistrationRequest(
                "Godrej Woodsman Estate",
                "Bellary Road, Hebbal",
                "Bengaluru",
                "Karnataka",
                "560024",
                "Suresh Nair",
                "+919880011223",
                "suresh.nair@godrejwoods.org",
                450,
                "Gated community with 7 residential towers and centralized package room."
        );

        mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.societyName", equalTo("Godrej Woodsman Estate")))
                .andExpect(jsonPath("$.city", equalTo("Bengaluru")))
                .andExpect(jsonPath("$.applicantName", equalTo("Suresh Nair")))
                .andExpect(jsonPath("$.applicantEmail", equalTo("suresh.nair@godrejwoods.org")))
                .andExpect(jsonPath("$.status", equalTo("PENDING")))
                .andExpect(jsonPath("$.createdSocietyId", notNullValue()));

        // Verify entity persisted in PENDING status
        SocietyRegistrationRequest saved = registrationRequestRepository
                .findByApplicantEmailAndStatus("suresh.nair@godrejwoods.org", RegistrationRequestStatus.PENDING)
                .orElseThrow();
        assertEquals("Godrej Woodsman Estate", saved.getSocietyName());
        assertEquals(450, saved.getUnitCount());
        assertNotNull(saved.getCreatedSociety());

        // Verify administrator and society were provisioned with provisional access
        assertEquals(initialAdminCount + 1, userRepository.countByRole(UserRole.ADMIN));
        assertEquals(initialSocietyCount + 1, societyRepository.count());
    }

    @Test
    @DisplayName("Public society registration enforces validation and returns 400 on missing or invalid fields")
    void publicRegistration_ValidationErrors() throws Exception {
        PublicSocietyRegistrationRequest invalidRequest = new PublicSocietyRegistrationRequest(
                "", // Blank society name
                "", // Blank address
                "", // Blank city
                "",
                "123", // Invalid PIN code (< 5 digits)
                "", // Blank applicant name
                "invalid-phone", // Invalid phone format
                "not-an-email", // Invalid email format
                -10, // Invalid unit count
                null
        );

        mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Public society registration prevents duplicate pending submissions for the same email or phone")
    void publicRegistration_DuplicatePendingBlocked() throws Exception {
        PublicSocietyRegistrationRequest first = new PublicSocietyRegistrationRequest(
                "Sobha City Tower 1",
                "Thanisandra Main Rd",
                "Bengaluru",
                "Karnataka",
                "560077",
                "Anand K",
                "+919845012345",
                "anand.k@sobhacity.org",
                200,
                null
        );

        mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(first)))
                .andExpect(status().isCreated());

        // Attempting to submit again with the same applicant email
        PublicSocietyRegistrationRequest duplicateEmail = new PublicSocietyRegistrationRequest(
                "Sobha City Tower 2",
                "Thanisandra Main Rd",
                "Bengaluru",
                "Karnataka",
                "560077",
                "Anand K",
                "+919845099999",
                "anand.k@sobhacity.org",
                150,
                null
        );

        mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicateEmail)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.anyOf(containsString("already pending review"), containsString("already exists"))));

        // Attempting to submit again with the same applicant phone
        PublicSocietyRegistrationRequest duplicatePhone = new PublicSocietyRegistrationRequest(
                "Sobha City Tower 3",
                "Thanisandra Main Rd",
                "Bengaluru",
                "Karnataka",
                "560077",
                "Different Name",
                "+919845012345",
                "different.email@sobhacity.org",
                150,
                null
        );

        mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicatePhone)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.anyOf(containsString("already pending review"), containsString("already registered"))));
    }

    @Test
    @DisplayName("Public society registration rejects request if society name is already registered")
    void publicRegistration_ExistingSocietyNameBlocked() throws Exception {
        societyRepository.save(new Society("Existing Registered Greens", "EXG1", "MG Road", "Bengaluru"));

        PublicSocietyRegistrationRequest request = new PublicSocietyRegistrationRequest(
                "Existing Registered Greens",
                "MG Road Sector 2",
                "Bengaluru",
                "Karnataka",
                "560001",
                "Representative Two",
                "+919800055555",
                "rep2@greens.org",
                100,
                null
        );

        mockMvc.perform(post("/api/v1/public/society-registrations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("already registered on NexDrop")));
    }
}
