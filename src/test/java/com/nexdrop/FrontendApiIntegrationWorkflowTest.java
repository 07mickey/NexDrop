package com.nexdrop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.config.DemoDataInitializer;
import com.nexdrop.domain.delivery.model.DeliverySlot;
import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration test verifying that all API endpoints invoked by the React frontend
 * execute cleanly without encountering HTTP 500 Internal Server Errors.
 */
@SpringBootTest
@ActiveProfiles({"test", "demo"})
public class FrontendApiIntegrationWorkflowTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private DemoDataInitializer demoDataInitializer;

    @Autowired
    private SocietyRepository societyRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ApartmentUnitRepository unitRepository;

    @Autowired
    private DeliverySlotRepository slotRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private Long demoSocietyId;
    private User staffUser;
    private User residentUser;
    private User runnerUser;
    private Long demoUnitId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        // Seed demo environment
        demoDataInitializer.onApplicationReady();

        Society demoSociety = societyRepository.findByCode("PO-01").orElseThrow();
        demoSocietyId = demoSociety.getId();

        staffUser = userRepository.findBySocietyIdAndPhoneNumber(demoSocietyId, "+919100000001").orElseThrow();
        residentUser = userRepository.findBySocietyIdAndPhoneNumber(demoSocietyId, "+919200000002").orElseThrow();
        runnerUser = userRepository.findBySocietyIdAndPhoneNumber(demoSocietyId, "+919300000003").orElseThrow();
        demoUnitId = residentUser.getUnit().getId();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM delivery_attempts");
        jdbcTemplate.update("DELETE FROM handover_otps");
        jdbcTemplate.update("DELETE FROM delivery_assignments");
        jdbcTemplate.update("DELETE FROM booking_parcels");
        jdbcTemplate.update("DELETE FROM delivery_bookings");
        jdbcTemplate.update("DELETE FROM notifications");
        jdbcTemplate.update("DELETE FROM parcel_photos");
        jdbcTemplate.update("DELETE FROM parcel_intakes");
        jdbcTemplate.update("DELETE FROM parcel_otp_authorization_history");
        jdbcTemplate.update("DELETE FROM parcel_otp_authorizations");
        jdbcTemplate.update("DELETE FROM parcel_history");
        jdbcTemplate.update("DELETE FROM parcels");
    }

    @Test
    @DisplayName("Verify Frontend Login & Profile Retrieval (No HTTP 500)")
    void testFrontendLoginAndProfile() throws Exception {
        // 1. Resident Login
        String loginPayload = String.format("""
                {
                    "phoneNumber": "+919200000002",
                    "password": "ResidentPass123!",
                    "societyId": %d
                }
                """, demoSocietyId);

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("RESIDENT"))
                .andExpect(jsonPath("$.user.societyId").value(demoSocietyId))
                .andReturn();

        String token = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .get("accessToken").asText();

        // 2. Fetch authenticated profile (/api/v1/auth/me)
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.role").value("RESIDENT"));
    }

    @Test
    @DisplayName("Verify Resident Dashboard Initial Requests (No HTTP 500)")
    void testResidentDashboardInitialLoad() throws Exception {
        String token = authenticateUser("+919200000002", "ResidentPass123!");

        // 1. List resident parcels
        mockMvc.perform(get("/api/v1/parcels/resident")
                        .param("societyId", String.valueOf(demoSocietyId))
                        .param("residentId", String.valueOf(residentUser.getId()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // 2. List eligible parcels
        mockMvc.perform(get("/api/v1/delivery-bookings/eligible-parcels")
                        .param("societyId", String.valueOf(demoSocietyId))
                        .param("residentId", String.valueOf(residentUser.getId()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // 3. List available delivery slots
        mockMvc.perform(get("/api/v1/delivery-slots/available")
                        .param("societyId", String.valueOf(demoSocietyId))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // 4. List resident bookings
        mockMvc.perform(get("/api/v1/delivery-bookings/resident")
                        .param("societyId", String.valueOf(demoSocietyId))
                        .param("residentId", String.valueOf(residentUser.getId()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Verify Reception Staff Dashboard Initial Requests (No HTTP 500)")
    void testReceptionDashboardInitialLoad() throws Exception {
        String token = authenticateUser("+919100000001", "StaffPass123!");

        // 1. List society parcels
        mockMvc.perform(get("/api/v1/parcels/society")
                        .param("societyId", String.valueOf(demoSocietyId))
                        .param("staffId", String.valueOf(staffUser.getId()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // 2. List unassigned bookings
        mockMvc.perform(get("/api/v1/delivery-assignments/unassigned")
                        .param("societyId", String.valueOf(demoSocietyId))
                        .param("staffId", String.valueOf(staffUser.getId()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // 3. List eligible runners
        mockMvc.perform(get("/api/v1/delivery-assignments/eligible-runners")
                        .param("societyId", String.valueOf(demoSocietyId))
                        .param("staffId", String.valueOf(staffUser.getId()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // 4. List society residents directory (No hardcoded IDs)
        mockMvc.perform(get("/api/v1/society/residents")
                        .param("societyId", String.valueOf(demoSocietyId))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$[0].unitId").isNotEmpty());

        // 5. List society apartment units directory
        mockMvc.perform(get("/api/v1/society/units")
                        .param("societyId", String.valueOf(demoSocietyId))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))));
    }

    @Test
    @DisplayName("Verify Delivery Runner Dashboard Initial Requests (No HTTP 500)")
    void testRunnerDashboardInitialLoad() throws Exception {
        String token = authenticateUser("+919300000003", "RunnerPass123!");

        // List assigned deliveries
        mockMvc.perform(get("/api/v1/runner/deliveries")
                        .param("societyId", String.valueOf(demoSocietyId))
                        .param("runnerId", String.valueOf(runnerUser.getId()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Verify Full Delivery Lifecycle from Reception Intake to Runner OTP Verification (No HTTP 500)")
    void testFullDeliveryLifecycle() throws Exception {
        String staffToken = authenticateUser("+919100000001", "StaffPass123!");
        String residentToken = authenticateUser("+919200000002", "ResidentPass123!");
        String runnerToken = authenticateUser("+919300000003", "RunnerPass123!");

        // Step 1: Reception Intake
        String intakePayload = String.format("""
                {
                    "societyId": %d,
                    "unitId": %d,
                    "residentId": %d,
                    "staffId": %d,
                    "trackingNumber": "TRK-FRONTEND-500-TEST",
                    "courierPartner": "BlueDart",
                    "holdingLocation": "RACK-TEST-01",
                    "conditionStatus": "INTACT",
                    "deliveryRestriction": "STANDARD"
                }
                """, demoSocietyId, demoUnitId, residentUser.getId(), staffUser.getId());

        MvcResult intakeResult = mockMvc.perform(post("/api/v1/parcels/intake")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(intakePayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andReturn();

        long parcelId = objectMapper.readTree(intakeResult.getResponse().getContentAsString())
                .get("id").asLong();

        // Step 2: Resident creates booking
        List<DeliverySlot> slots = slotRepository.findAll();
        assertThat(slots).isNotEmpty();
        long slotId = slots.get(0).getId();

        String bookingPayload = String.format("""
                {
                    "societyId": %d,
                    "residentId": %d,
                    "unitId": %d,
                    "bookingType": "DOORSTEP_DELIVERY",
                    "slotId": %d,
                    "parcelIds": [%d],
                    "deliveryNotes": "Please leave at door"
                }
                """, demoSocietyId, residentUser.getId(), demoUnitId, slotId, parcelId);

        MvcResult bookingResult = mockMvc.perform(post("/api/v1/delivery-bookings")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andReturn();

        long bookingId = objectMapper.readTree(bookingResult.getResponse().getContentAsString())
                .get("id").asLong();
        String rawOtp = objectMapper.readTree(bookingResult.getResponse().getContentAsString())
                .get("initialHandoverOtp").asText();
        assertThat(rawOtp).isNotBlank();

        // Step 3: Reception assigns runner
        String assignPayload = String.format("""
                {
                    "societyId": %d,
                    "bookingId": %d,
                    "runnerId": %d,
                    "assignedByUserId": %d
                }
                """, demoSocietyId, bookingId, runnerUser.getId(), staffUser.getId());

        MvcResult assignResult = mockMvc.perform(post("/api/v1/delivery-assignments")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andReturn();

        long assignmentId = objectMapper.readTree(assignResult.getResponse().getContentAsString())
                .get("id").asLong();

        // Step 4: Resident inspects Handover OTP metadata (status ACTIVE, max 3 attempts)
        mockMvc.perform(get("/api/v1/delivery-bookings/" + bookingId + "/handover-otp")
                        .param("societyId", String.valueOf(demoSocietyId))
                        .param("residentId", String.valueOf(residentUser.getId()))
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.maxAttempts").value(3));

        // Step 5: Runner verifies OTP and completes delivery
        String verifyPayload = String.format("""
                {
                    "societyId": %d,
                    "assignmentId": %d,
                    "bookingId": %d,
                    "runnerId": %d,
                    "rawOtp": "%s",
                    "runnerNotes": "Delivered successfully",
                    "parcelOutcomes": [
                        {
                            "parcelId": %d,
                            "itemDeliveryStatus": "DELIVERED",
                            "outcomeNotes": "Handed to resident at door"
                        }
                    ]
                }
                """, demoSocietyId, assignmentId, bookingId, runnerUser.getId(), rawOtp, parcelId);

        mockMvc.perform(post("/api/v1/delivery-attempts/verify-otp")
                        .header("Authorization", "Bearer " + runnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptStatus").value("SUCCESSFUL_HANDOVER"))
                .andExpect(jsonPath("$.bookingId").value(bookingId));

        // Step 6: Verify parcel status is now DELIVERED_TO_DOORSTEP
        mockMvc.perform(get("/api/v1/parcels/" + parcelId)
                        .param("societyId", String.valueOf(demoSocietyId))
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED_TO_DOORSTEP"));
    }

    private String authenticateUser(String phone, String password) throws Exception {
        String payload = String.format("""
                {
                    "phoneNumber": "%s",
                    "password": "%s",
                    "societyId": %d
                }
                """, phone, password, demoSocietyId);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("accessToken").asText();
    }
}
