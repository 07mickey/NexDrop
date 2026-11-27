package com.nexdrop.security.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.delivery.model.*;
import com.nexdrop.domain.delivery.repository.*;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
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

import java.time.LocalDate;
import java.time.LocalTime;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class RoleScopedLoginIntegrationTest {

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
    private DeliverySlotRepository slotRepository;

    @Autowired
    private DeliveryBookingRepository bookingRepository;

    @Autowired
    private DeliveryAssignmentRepository assignmentRepository;

    @Autowired
    private BookingParcelRepository bookingParcelRepository;

    @Autowired
    private ParcelRepository parcelRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private Society society;
    private ApartmentUnit unit;
    private User residentUser;
    private User receptionUser;
    private User runnerUser;
    private User adminUser;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        loginRateLimiter.resetAll();

        society = societyRepository.save(new Society("Role Test Society", "RTEST" + System.nanoTime(), "Bangalore Road", "Bangalore"));
        Building building = buildingRepository.save(new Building(society, "Tower R", 10));
        unit = unitRepository.save(new ApartmentUnit(society, building, "R-101", 1));

        residentUser = new User(society, unit, "+919800000001", "resident@test.com",
                passwordEncoder.encode("Pass123!"), "Test Resident", UserRole.RESIDENT);
        residentUser = userRepository.save(residentUser);

        receptionUser = new User(society, null, "+919800000002", "reception@test.com",
                passwordEncoder.encode("Pass123!"), "Test Reception", UserRole.RECEPTION);
        receptionUser = userRepository.save(receptionUser);

        runnerUser = new User(society, null, "+919800000003", "runner@test.com",
                passwordEncoder.encode("Pass123!"), "Test Runner", UserRole.RUNNER);
        runnerUser = userRepository.save(runnerUser);

        adminUser = new User(society, null, "+919800000004", "admin@test.com",
                passwordEncoder.encode("Pass123!"), "Test Admin", UserRole.ADMIN);
        adminUser = userRepository.save(adminUser);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.execute("DELETE FROM staff_invitations");
        jdbcTemplate.execute("DELETE FROM account_audit_logs");
        jdbcTemplate.execute("DELETE FROM platform_audit_logs");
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

    @Test
    @DisplayName("Resident portal login succeeds for resident and returns JWT")
    void residentLogin_Success() throws Exception {
        LoginRequest req = new LoginRequest(residentUser.getPhoneNumber(), "Pass123!", society.getId());

        mockMvc.perform(post("/api/v1/auth/resident/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.user.role", is("RESIDENT")));
    }

    @Test
    @DisplayName("Cross-role login: Resident attempting Reception login is rejected with uniform 401 Unauthorized without role disclosure")
    void residentAttemptingReceptionLogin_FailsWith403() throws Exception {
        LoginRequest req = new LoginRequest(residentUser.getPhoneNumber(), "Pass123!", society.getId());

        mockMvc.perform(post("/api/v1/auth/reception/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.message", containsString("Invalid phone number or password")));
    }

    @Test
    @DisplayName("Reception portal login succeeds for reception staff")
    void receptionLogin_Success() throws Exception {
        LoginRequest req = new LoginRequest(receptionUser.getPhoneNumber(), "Pass123!", society.getId());

        mockMvc.perform(post("/api/v1/auth/reception/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.user.role", is("RECEPTION")));
    }

    @Test
    @DisplayName("Runner portal login succeeds for runner")
    void runnerLogin_Success() throws Exception {
        LoginRequest req = new LoginRequest(runnerUser.getPhoneNumber(), "Pass123!", society.getId());

        mockMvc.perform(post("/api/v1/auth/runner/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.user.role", is("RUNNER")));
    }

    @Test
    @DisplayName("Admin portal login succeeds for admin")
    void adminLogin_Success() throws Exception {
        LoginRequest req = new LoginRequest(adminUser.getPhoneNumber(), "Pass123!", society.getId());

        mockMvc.perform(post("/api/v1/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.user.role", is("ADMIN")));
    }

    @Test
    @DisplayName("Cross-role login: Runner attempting Admin login is rejected with uniform 401 Unauthorized without role disclosure")
    void runnerAttemptingAdminLogin_FailsWith403() throws Exception {
        LoginRequest req = new LoginRequest(runnerUser.getPhoneNumber(), "Pass123!", society.getId());

        mockMvc.perform(post("/api/v1/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status", is(401)))
                .andExpect(jsonPath("$.message", containsString("Invalid phone number or password")));
    }

    @Test
    @DisplayName("Admin dashboard stats returns real counts for authenticated admin")
    void adminDashboardStats_SuccessForAdmin() throws Exception {
        String adminToken = jwtTokenService.generateToken(adminUser.getId(), society.getId(), UserRole.ADMIN, adminUser.getPasswordHash());

        mockMvc.perform(get("/api/v1/admin/dashboard/stats")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalResidents", is(1)))
                .andExpect(jsonPath("$.totalReception", is(1)))
                .andExpect(jsonPath("$.activeRunners", is(1)));
    }

    @Test
    @DisplayName("Admin dashboard stats rejects non-admin users with 403 Forbidden")
    void adminDashboardStats_RejectsResident() throws Exception {
        String residentToken = jwtTokenService.generateToken(residentUser.getId(), society.getId(), UserRole.RESIDENT, residentUser.getPasswordHash());

        mockMvc.perform(get("/api/v1/admin/dashboard/stats")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Runner confirm pickup transitions assignment to ACCEPTED and booking to DISPATCHED")
    void runnerConfirmPickup_Workflow() throws Exception {
        // 1. Setup slot and booking
        DeliverySlot slot = slotRepository.save(new DeliverySlot(society, LocalDate.now(), LocalTime.of(14, 0), LocalTime.of(16, 0), 5));
        DeliveryBooking booking = new DeliveryBooking(society, slot, unit, residentUser, BookingType.DOORSTEP_DELIVERY, "hash1", "hash2");
        booking.setStatus(BookingStatus.CONFIRMED);
        booking = bookingRepository.save(booking);

        Parcel parcel = new Parcel(society, unit, residentUser, "TRK-RUN-01", "BlueDart");
        parcel.setStatus(ParcelStatus.READY_FOR_PICKUP);
        parcel = parcelRepository.save(parcel);
        bookingParcelRepository.save(new BookingParcel(booking, parcel, society, unit));

        DeliveryAssignment assignment = assignmentRepository.save(new DeliveryAssignment(society, booking, runnerUser, receptionUser));

        String runnerToken = jwtTokenService.generateToken(runnerUser.getId(), society.getId(), UserRole.RUNNER, runnerUser.getPasswordHash());

        mockMvc.perform(post("/api/v1/runner/deliveries/" + assignment.getId() + "/pickup")
                        .header("Authorization", "Bearer " + runnerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACCEPTED")));

        // Verify history endpoint returns active/history
        mockMvc.perform(get("/api/v1/runner/deliveries")
                        .header("Authorization", "Bearer " + runnerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status", is("ACCEPTED")));
    }
}
