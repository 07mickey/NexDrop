package com.nexdrop.security.auth;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class RoleAndSocietyAuthorizationIntegrationTest {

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
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private Society society1;
    private Society society2;
    private User resident1;
    private User reception1;
    private User runner1;

    @BeforeEach
    void setUp() {
        tearDown();
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        society1 = societyRepository.saveAndFlush(new Society("Society One", "S1", "Rd 1", "Bangalore"));
        society2 = societyRepository.saveAndFlush(new Society("Society Two", "S2", "Rd 2", "Bangalore"));

        Building b1 = buildingRepository.saveAndFlush(new Building(society1, "Tower 1", 5));
        ApartmentUnit u1 = unitRepository.saveAndFlush(new ApartmentUnit(society1, b1, "101", 1));

        resident1 = userRepository.saveAndFlush(new User(society1, u1, "+919800000010", "res@s1.com",
                passwordEncoder.encode("Pass123!"), "Resident One", UserRole.RESIDENT));
        reception1 = userRepository.saveAndFlush(new User(society1, null, "+919800000020", "rec@s1.com",
                passwordEncoder.encode("Pass123!"), "Reception One", UserRole.RECEPTION));
        runner1 = userRepository.saveAndFlush(new User(society1, null, "+919800000030", "run@s1.com",
                passwordEncoder.encode("Pass123!"), "Runner One", UserRole.RUNNER));
        userRepository.saveAndFlush(new User(society1, null, "+919800000040", "adm@s1.com",
                passwordEncoder.encode("Pass123!"), "Admin One", UserRole.ADMIN));
    }

    @AfterEach
    void tearDown() {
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
    @DisplayName("Resident role is forbidden (HTTP 403) from accessing staff runner assignment endpoints")
    void testResidentForbiddenFromStaffEndpoints() throws Exception {
        String residentToken = jwtTokenService.generateToken(resident1.getId(), society1.getId(), UserRole.RESIDENT, resident1.getPasswordHash());

        mockMvc.perform(get("/api/v1/delivery-assignments/unassigned")
                        .header("Authorization", "Bearer " + residentToken)
                        .param("societyId", society1.getId().toString())
                        .param("staffId", resident1.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("Resident role is forbidden (HTTP 403) from accessing runner delivery endpoints")
    void testResidentForbiddenFromRunnerEndpoints() throws Exception {
        String residentToken = jwtTokenService.generateToken(resident1.getId(), society1.getId(), UserRole.RESIDENT, resident1.getPasswordHash());

        mockMvc.perform(get("/api/v1/runner/deliveries")
                        .header("Authorization", "Bearer " + residentToken)
                        .param("societyId", society1.getId().toString())
                        .param("runnerId", resident1.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("Runner role is forbidden (HTTP 403) from accessing staff unassigned booking lists")
    void testRunnerForbiddenFromStaffEndpoints() throws Exception {
        String runnerToken = jwtTokenService.generateToken(runner1.getId(), society1.getId(), UserRole.RUNNER, runner1.getPasswordHash());

        mockMvc.perform(get("/api/v1/delivery-assignments/unassigned")
                        .header("Authorization", "Bearer " + runnerToken)
                        .param("societyId", society1.getId().toString())
                        .param("staffId", runner1.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("Reception role can access staff runner assignment endpoints")
    void testReceptionAllowedStaffEndpoints() throws Exception {
        String receptionToken = jwtTokenService.generateToken(reception1.getId(), society1.getId(), UserRole.RECEPTION, reception1.getPasswordHash());

        mockMvc.perform(get("/api/v1/delivery-assignments/unassigned")
                        .header("Authorization", "Bearer " + receptionToken)
                        .param("societyId", society1.getId().toString())
                        .param("staffId", reception1.getId().toString()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Runner role can access runner delivery endpoints")
    void testRunnerAllowedRunnerEndpoints() throws Exception {
        String runnerToken = jwtTokenService.generateToken(runner1.getId(), society1.getId(), UserRole.RUNNER, runner1.getPasswordHash());

        mockMvc.perform(get("/api/v1/runner/deliveries")
                        .header("Authorization", "Bearer " + runnerToken)
                        .param("societyId", society1.getId().toString())
                        .param("runnerId", runner1.getId().toString()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Cross-society isolation: caller from Society 1 is forbidden from accessing Society 2 data")
    void testCrossSocietyIsolationEnforced() throws Exception {
        String receptionToken = jwtTokenService.generateToken(reception1.getId(), society1.getId(), UserRole.RECEPTION, reception1.getPasswordHash());

        // Attempting to query Society 2
        mockMvc.perform(get("/api/v1/delivery-assignments/unassigned")
                        .header("Authorization", "Bearer " + receptionToken)
                        .param("societyId", society2.getId().toString())
                        .param("staffId", reception1.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }
}

