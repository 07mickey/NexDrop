package com.nexdrop.security.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.user.model.*;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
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
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class AuthenticationIntegrationTest {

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
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private Society society;
    private User activeResident;
    private User inactiveUser;

    @BeforeEach
    void setUp() {
        tearDown();
        loginRateLimiter.resetAll();
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        society = societyRepository.saveAndFlush(new Society("Silver Oak", "SO-01", "Koramangala", "Bangalore"));
        Building building = buildingRepository.saveAndFlush(new Building(society, "Block A", 4));
        ApartmentUnit unit = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "201", 2));

        activeResident = new User(society, unit, "+919900000001", "resident@so.com",
                passwordEncoder.encode("SecurePass123!"), "Aarav Sharma", UserRole.RESIDENT);
        activeResident.setActive(true);
        activeResident = userRepository.saveAndFlush(activeResident);

        inactiveUser = new User(society, unit, "+919900000002", "inactive@so.com",
                passwordEncoder.encode("SecurePass123!"), "Inactive User", UserRole.RESIDENT);
        inactiveUser.setActive(false);
        inactiveUser = userRepository.saveAndFlush(inactiveUser);
    }

    @AfterEach
    void tearDown() {
        if (loginRateLimiter != null) {
            loginRateLimiter.resetAll();
        }
        jdbcTemplate.update("DELETE FROM parcel_history");
        jdbcTemplate.update("DELETE FROM delivery_attempts");
        jdbcTemplate.update("DELETE FROM handover_otps");
        jdbcTemplate.update("DELETE FROM delivery_assignments");
        jdbcTemplate.update("DELETE FROM booking_parcels");
        jdbcTemplate.update("DELETE FROM delivery_bookings");
        jdbcTemplate.update("DELETE FROM delivery_slots");
        jdbcTemplate.update("DELETE FROM parcels");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM apartment_units");
        jdbcTemplate.update("DELETE FROM buildings");
        jdbcTemplate.update("DELETE FROM societies");
    }

    @Test
    @DisplayName("POST /api/v1/auth/login succeeds with valid credentials, returning JWT token and profile")
    void testLoginSuccess() throws Exception {
        LoginRequest request = new LoginRequest("+919900000001", "SecurePass123!", society.getId());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.tokenType", is("Bearer")))
                .andExpect(jsonPath("$.expiresIn", is(1800)))
                .andExpect(jsonPath("$.user.id", is(activeResident.getId().intValue())))
                .andExpect(jsonPath("$.user.phoneNumber", is("+919900000001")))
                .andExpect(jsonPath("$.user.role", is("RESIDENT")));
    }

    @Test
    @DisplayName("POST /api/v1/auth/login rejects incorrect password with HTTP 401 Unauthorized")
    void testLoginInvalidPassword() throws Exception {
        LoginRequest request = new LoginRequest("+919900000001", "WrongPassword!", society.getId());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("Unauthorized")))
                .andExpect(jsonPath("$.message", is("Invalid phone number or password")));
    }

    @Test
    @DisplayName("POST /api/v1/auth/login rejects non-existent phone number with HTTP 401 Unauthorized")
    void testLoginUnknownPhone() throws Exception {
        LoginRequest request = new LoginRequest("+919999999999", "SomePassword!", society.getId());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("Unauthorized")));
    }

    @Test
    @DisplayName("POST /api/v1/auth/login rejects inactive user accounts with HTTP 403 Forbidden")
    void testLoginInactiveAccount() throws Exception {
        LoginRequest request = new LoginRequest("+919900000002", "SecurePass123!", society.getId());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status", is(403)))
                .andExpect(jsonPath("$.message", containsString("account is inactive")));
    }

    @Test
    @DisplayName("POST /api/v1/auth/login blocks brute force attempts with HTTP 429 Too Many Requests")
    void testLoginRateLimitingBlocksBruteForce() throws Exception {
        LoginRequest failedRequest = new LoginRequest("+919900000001", "WrongPass!", society.getId());

        // Execute 5 failed attempts
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(failedRequest)))
                    .andExpect(status().isUnauthorized());
        }

        // 6th attempt must be rejected with 429 Too Many Requests without leaking credential status
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(failedRequest)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status", is(429)))
                .andExpect(jsonPath("$.error", is("Too Many Requests")))
                .andExpect(jsonPath("$.message", containsString("Too many failed login attempts")));
    }

    @Test
    @DisplayName("GET /api/v1/auth/me returns authenticated caller profile when valid JWT is supplied")
    void testGetAuthenticatedUserProfile() throws Exception {
        String token = jwtTokenService.generateToken(activeResident.getId(), society.getId(), UserRole.RESIDENT, activeResident.getPasswordHash());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(activeResident.getId().intValue())))
                .andExpect(jsonPath("$.fullName", is("Aarav Sharma")))
                .andExpect(jsonPath("$.phoneNumber", is("+919900000001")))
                .andExpect(jsonPath("$.role", is("RESIDENT")));
    }

    @Test
    @DisplayName("GET /api/v1/auth/me rejects unauthenticated request with HTTP 401 Unauthorized")
    void testGetMeWithoutToken() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.error", is("Unauthorized")));
    }

    @Test
    @DisplayName("GET /api/v1/auth/me rejects tampered JWT signature with HTTP 401 Unauthorized")
    void testGetMeWithTamperedSignature() throws Exception {
        String token = jwtTokenService.generateToken(activeResident.getId(), society.getId(), UserRole.RESIDENT, activeResident.getPasswordHash());
        String tamperedToken = token.substring(0, token.length() - 5) + "abcde";

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)));
    }
}

