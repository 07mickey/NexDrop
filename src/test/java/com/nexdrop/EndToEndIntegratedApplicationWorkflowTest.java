package com.nexdrop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.delivery.dto.*;
import com.nexdrop.domain.delivery.model.*;
import com.nexdrop.domain.delivery.repository.*;
import com.nexdrop.domain.parcel.dto.DirectDeliveryConfirmRequest;
import com.nexdrop.domain.parcel.dto.RegisterParcelRequest;
import com.nexdrop.domain.parcel.dto.ReturnToStorageRequest;
import com.nexdrop.domain.parcel.model.DeliveryRestriction;
import com.nexdrop.domain.parcel.model.PackageCondition;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Complete End-to-End Integrated Application Workflow Test for Phase 7 MVP.
 * Verifies all 10 major workflow steps, JWT-authenticated user journeys across all roles,
 * self-pickup, booking cancellation, delivery failure, and OPEN_BOX restriction enforcement.
 */
@SpringBootTest
@ActiveProfiles("test")
public class EndToEndIntegratedApplicationWorkflowTest {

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
    private DeliverySlotRepository slotRepository;

    @Autowired
    private DeliveryBookingRepository bookingRepository;

    @Autowired
    private DeliveryAssignmentRepository assignmentRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private Society society;
    private Building building;
    private ApartmentUnit unit;
    private User resident;
    private User runner;
    private User staff;
    private DeliverySlot slot;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        society = societyRepository.saveAndFlush(new Society("Prestige Oasis", "PO-01", "Whitefield", "Bangalore"));
        building = buildingRepository.saveAndFlush(new Building(society, "Tower B", 12));
        unit = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "304", 3));

        staff = new User(society, null, "+919100000001", "reception@po.com",
                passwordEncoder.encode("StaffPass123!"), "Reception Staff", UserRole.RECEPTION);
        staff.setActive(true);
        staff = userRepository.saveAndFlush(staff);

        resident = new User(society, unit, "+919200000002", "resident@po.com",
                passwordEncoder.encode("ResidentPass123!"), "Vikram Sen", UserRole.RESIDENT);
        resident.setActive(true);
        resident = userRepository.saveAndFlush(resident);

        runner = new User(society, null, "+919300000003", "runner@po.com",
                passwordEncoder.encode("RunnerPass123!"), "Ramesh Kumar", UserRole.RUNNER);
        runner.setActive(true);
        runner = userRepository.saveAndFlush(runner);

        slot = slotRepository.saveAndFlush(new DeliverySlot(
                society,
                LocalDate.now().plusDays(1),
                LocalTime.of(18, 0),
                LocalTime.of(20, 0),
                10
        ));
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    private void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM parcel_photos");
        jdbcTemplate.update("DELETE FROM parcel_intakes");
        jdbcTemplate.update("DELETE FROM parcel_history");
        jdbcTemplate.update("DELETE FROM otp_access_logs");
        jdbcTemplate.update("DELETE FROM courier_otp_delegations");
        jdbcTemplate.update("DELETE FROM delivery_attempts");
        jdbcTemplate.update("DELETE FROM handover_otps");
        jdbcTemplate.update("DELETE FROM delivery_assignments");
        jdbcTemplate.update("DELETE FROM booking_parcels");
        jdbcTemplate.update("DELETE FROM delivery_bookings");
        jdbcTemplate.update("DELETE FROM delivery_slots");
        jdbcTemplate.update("DELETE FROM notifications");
        jdbcTemplate.update("DELETE FROM parcel_otp_authorization_history");
        jdbcTemplate.update("DELETE FROM parcel_otp_authorizations");
        jdbcTemplate.update("DELETE FROM parcels");
        jdbcTemplate.update("DELETE FROM staff_invitations");
        jdbcTemplate.update("DELETE FROM account_audit_logs");
        jdbcTemplate.update("DELETE FROM platform_audit_logs");
        jdbcTemplate.update("DELETE FROM society_registration_requests");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM apartment_units");
        jdbcTemplate.update("DELETE FROM buildings");
        jdbcTemplate.update("DELETE FROM societies");
    }

    private String loginAndGetToken(String phoneNumber, String password, Long societyId) throws Exception {
        LoginRequest loginRequest = new LoginRequest(phoneNumber, password, societyId);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode responseNode = objectMapper.readTree(result.getResponse().getContentAsString());
        return responseNode.get("accessToken").asText();
    }

    @Test
    @DisplayName("Complete 10-Step End-to-End Doorstep Delivery Journey via MockMvc and JWT")
    void testCompleteEndToEndDoorstepDeliveryWorkflow() throws Exception {
        // =========================================================================
        // Step 1: Reception Login -> Generates Reception JWT
        // =========================================================================
        String receptionToken = loginAndGetToken("+919100000001", "StaffPass123!", society.getId());
        assertThat(receptionToken).isNotBlank();

        // =========================================================================
        // Step 2: Reception registers incoming parcel into storage
        // =========================================================================
        RegisterParcelRequest registerRequest = new RegisterParcelRequest(
                society.getId(),
                unit.getId(),
                resident.getId(),
                staff.getId(),
                "TRK-E2E-001",
                "Amazon",
                "BlueDart",
                "Electronics Box",
                DeliveryRestriction.STANDARD,
                "RACK-B-12",
                PackageCondition.INTACT,
                "Intake verified",
                List.of()
        );

        MvcResult intakeResult = mockMvc.perform(post("/api/v1/parcels/intake")
                        .header("Authorization", "Bearer " + receptionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RECEIVED_AT_RECEPTION"))
                .andExpect(jsonPath("$.trackingNumber").value("TRK-E2E-001"))
                .andReturn();

        JsonNode intakeNode = objectMapper.readTree(intakeResult.getResponse().getContentAsString());
        Long parcelId = intakeNode.get("id").asLong();

        // =========================================================================
        // Step 3: Resident Login -> Generates Resident JWT
        // =========================================================================
        String residentToken = loginAndGetToken("+919200000002", "ResidentPass123!", society.getId());
        assertThat(residentToken).isNotBlank();

        // Verify resident identity profile
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RESIDENT"))
                .andExpect(jsonPath("$.id").value(resident.getId()));

        // =========================================================================
        // Step 4: Resident views eligible parcels for doorstep delivery
        // =========================================================================
        mockMvc.perform(get("/api/v1/delivery-bookings/eligible-parcels")
                        .header("Authorization", "Bearer " + residentToken)
                        .param("societyId", society.getId().toString())
                        .param("residentId", resident.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(parcelId))
                .andExpect(jsonPath("$[0].trackingNumber").value("TRK-E2E-001"));

        // =========================================================================
        // Step 5: Resident books delivery slot -> Receives booking ID and initial OTP
        // =========================================================================
        CreateBookingRequest bookingRequest = new CreateBookingRequest(
                society.getId(),
                resident.getId(),
                unit.getId(),
                BookingType.DOORSTEP_DELIVERY,
                slot.getId(),
                List.of(parcelId),
                "Leave with security guard if not home",
                "idemp-e2e-1"
        );

        MvcResult bookingResult = mockMvc.perform(post("/api/v1/delivery-bookings")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookingRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.initialHandoverOtp").isString())
                .andReturn();

        JsonNode bookingNode = objectMapper.readTree(bookingResult.getResponse().getContentAsString());
        Long bookingId = bookingNode.get("id").asLong();
        String rawOtp = bookingNode.get("initialHandoverOtp").asText();
        assertThat(rawOtp).matches("^[0-9]{6}$");

        // =========================================================================
        // Step 6: Reception views unassigned bookings and assigns runner
        // =========================================================================
        mockMvc.perform(get("/api/v1/delivery-assignments/unassigned")
                        .header("Authorization", "Bearer " + receptionToken)
                        .param("societyId", society.getId().toString())
                        .param("staffId", staff.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(bookingId));

        AssignRunnerRequest assignRequest = new AssignRunnerRequest(
                society.getId(),
                bookingId,
                runner.getId(),
                staff.getId()
        );

        MvcResult assignResult = mockMvc.perform(post("/api/v1/delivery-assignments")
                        .header("Authorization", "Bearer " + receptionToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(assignRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.runnerId").value(runner.getId()))
                .andReturn();

        JsonNode assignNode = objectMapper.readTree(assignResult.getResponse().getContentAsString());
        Long assignmentId = assignNode.get("id").asLong();

        // =========================================================================
        // Step 7: Runner Login -> Generates Runner JWT
        // =========================================================================
        String runnerToken = loginAndGetToken("+919300000003", "RunnerPass123!", society.getId());
        assertThat(runnerToken).isNotBlank();

        // =========================================================================
        // Step 8: Runner queries assigned deliveries
        // =========================================================================
        mockMvc.perform(get("/api/v1/runner/deliveries")
                        .header("Authorization", "Bearer " + runnerToken)
                        .param("societyId", society.getId().toString())
                        .param("runnerId", runner.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(assignmentId))
                .andExpect(jsonPath("$[0].bookingId").value(bookingId));

        // =========================================================================
        // Step 9: Runner verifies OTP and completes delivery
        // =========================================================================
        VerifyOtpAndDeliverRequest verifyRequest = new VerifyOtpAndDeliverRequest(
                society.getId(),
                assignmentId,
                bookingId,
                runner.getId(),
                rawOtp,
                "Handed to resident at door",
                List.of(new ParcelOutcomeItem(parcelId, ItemDeliveryStatus.DELIVERED, "Delivered successfully"))
        );

        mockMvc.perform(post("/api/v1/delivery-attempts/verify-otp")
                        .header("Authorization", "Bearer " + runnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptStatus").value("SUCCESSFUL_HANDOVER"));

        // =========================================================================
        // Step 10: Verify final database consistency across all entities
        // =========================================================================
        DeliveryBooking finalBooking = bookingRepository.findById(bookingId).orElseThrow();
        assertThat(finalBooking.getStatus()).isEqualTo(BookingStatus.COMPLETED);

        DeliveryAssignment finalAssignment = assignmentRepository.findById(assignmentId).orElseThrow();
        assertThat(finalAssignment.getStatus()).isEqualTo(AssignmentStatus.COMPLETED);

        Parcel finalParcel = parcelRepository.findById(parcelId).orElseThrow();
        assertThat(finalParcel.getStatus()).isEqualTo(ParcelStatus.DELIVERED_TO_DOORSTEP);

        // Verify custody audit history recorded transition
        mockMvc.perform(get("/api/v1/parcels/" + parcelId + "/history")
                        .header("Authorization", "Bearer " + residentToken)
                        .param("societyId", society.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(2))));
    }

    @Test
    @DisplayName("Self-Pickup / Direct Delivery Workflow bypasses runner delivery slot")
    void testDirectPickupWorkflow() throws Exception {
        String staffToken = loginAndGetToken("+919100000001", "StaffPass123!", society.getId());
        String residentToken = loginAndGetToken("+919200000002", "ResidentPass123!", society.getId());

        // Reception intakes parcel
        RegisterParcelRequest registerRequest = new RegisterParcelRequest(
                society.getId(),
                unit.getId(),
                resident.getId(),
                staff.getId(),
                "TRK-DIRECT-001",
                "Flipkart",
                "Ekart",
                "Book parcel",
                DeliveryRestriction.STANDARD,
                "RACK-A-01",
                PackageCondition.INTACT,
                "Direct intake",
                List.of()
        );

        MvcResult intakeResult = mockMvc.perform(post("/api/v1/parcels/intake")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        Long parcelId = objectMapper.readTree(intakeResult.getResponse().getContentAsString()).get("id").asLong();

        // Resident confirms direct pickup
        DirectDeliveryConfirmRequest confirmRequest = new DirectDeliveryConfirmRequest(
                society.getId(),
                resident.getId(),
                "Picked up in-person directly"
        );

        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/confirm-direct")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(confirmRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED_DIRECT_RESIDENT_CONFIRMED"));

        Parcel parcel = parcelRepository.findById(parcelId).orElseThrow();
        assertThat(parcel.getStatus()).isEqualTo(ParcelStatus.DELIVERED_DIRECT_RESIDENT_CONFIRMED);
    }

    @Test
    @DisplayName("Booking Cancellation Workflow releases parcels and updates slot capacity")
    void testBookingCancellationWorkflow() throws Exception {
        String staffToken = loginAndGetToken("+919100000001", "StaffPass123!", society.getId());
        String residentToken = loginAndGetToken("+919200000002", "ResidentPass123!", society.getId());

        RegisterParcelRequest registerRequest = new RegisterParcelRequest(
                society.getId(),
                unit.getId(),
                resident.getId(),
                staff.getId(),
                "TRK-CANCEL-001",
                "Myntra",
                "Delhivery",
                "Clothing",
                DeliveryRestriction.STANDARD,
                "RACK-C-05",
                PackageCondition.INTACT,
                "Intake for cancel test",
                List.of()
        );

        MvcResult intakeResult = mockMvc.perform(post("/api/v1/parcels/intake")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        Long parcelId = objectMapper.readTree(intakeResult.getResponse().getContentAsString()).get("id").asLong();

        CreateBookingRequest bookingRequest = new CreateBookingRequest(
                society.getId(),
                resident.getId(),
                unit.getId(),
                BookingType.DOORSTEP_DELIVERY,
                slot.getId(),
                List.of(parcelId),
                "Can leave if not there",
                "idemp-cancel-1"
        );

        MvcResult bookingResult = mockMvc.perform(post("/api/v1/delivery-bookings")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookingRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        Long bookingId = objectMapper.readTree(bookingResult.getResponse().getContentAsString()).get("id").asLong();

        // Resident cancels booking
        mockMvc.perform(post("/api/v1/delivery-bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + residentToken)
                        .param("societyId", society.getId().toString())
                        .param("residentId", resident.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        DeliveryBooking cancelledBooking = bookingRepository.findById(bookingId).orElseThrow();
        assertThat(cancelledBooking.getStatus()).isEqualTo(BookingStatus.CANCELLED);

        // Parcel is released and eligible again
        mockMvc.perform(get("/api/v1/delivery-bookings/eligible-parcels")
                        .header("Authorization", "Bearer " + residentToken)
                        .param("societyId", society.getId().toString())
                        .param("residentId", resident.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(parcelId));

        // Slot booked count decremented
        DeliverySlot refreshedSlot = slotRepository.findById(slot.getId()).orElseThrow();
        assertThat(refreshedSlot.getBookedCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("Delivery Failure and Return to Storage rack workflow")
    void testDeliveryFailureAndReturnToStorageWorkflow() throws Exception {
        String staffToken = loginAndGetToken("+919100000001", "StaffPass123!", society.getId());
        String residentToken = loginAndGetToken("+919200000002", "ResidentPass123!", society.getId());
        String runnerToken = loginAndGetToken("+919300000003", "RunnerPass123!", society.getId());

        RegisterParcelRequest registerRequest = new RegisterParcelRequest(
                society.getId(),
                unit.getId(),
                resident.getId(),
                staff.getId(),
                "TRK-FAIL-001",
                "Blinkit",
                "Internal",
                "Groceries",
                DeliveryRestriction.STANDARD,
                "RACK-D-01",
                PackageCondition.INTACT,
                "Intake for fail test",
                List.of()
        );

        MvcResult intakeResult = mockMvc.perform(post("/api/v1/parcels/intake")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        Long parcelId = objectMapper.readTree(intakeResult.getResponse().getContentAsString()).get("id").asLong();

        CreateBookingRequest bookingRequest = new CreateBookingRequest(
                society.getId(),
                resident.getId(),
                unit.getId(),
                BookingType.DOORSTEP_DELIVERY,
                slot.getId(),
                List.of(parcelId),
                "Leave at door",
                "idemp-fail-1"
        );

        MvcResult bookingResult = mockMvc.perform(post("/api/v1/delivery-bookings")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookingRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        Long bookingId = objectMapper.readTree(bookingResult.getResponse().getContentAsString()).get("id").asLong();

        AssignRunnerRequest assignRequest = new AssignRunnerRequest(
                society.getId(),
                bookingId,
                runner.getId(),
                staff.getId()
        );

        MvcResult assignResult = mockMvc.perform(post("/api/v1/delivery-assignments")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(assignRequest)))
                .andExpect(status().isCreated())
                .andReturn();

        Long assignmentId = objectMapper.readTree(assignResult.getResponse().getContentAsString()).get("id").asLong();

        // Runner records delivery failure: Resident unavailable
        RecordDeliveryFailureRequest failureRequest = new RecordDeliveryFailureRequest(
                society.getId(),
                assignmentId,
                bookingId,
                runner.getId(),
                AttemptStatus.RESIDENT_UNAVAILABLE,
                "Doorbell not answered after 3 attempts",
                List.of(new ParcelOutcomeItem(parcelId, ItemDeliveryStatus.PENDING, "Resident not available"))
        );

        mockMvc.perform(post("/api/v1/delivery-attempts/record-failure")
                        .header("Authorization", "Bearer " + runnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(failureRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attemptStatus").value("RESIDENT_UNAVAILABLE"))
                .andExpect(jsonPath("$.attemptNumber").value(1));

        // Verify parcel transitioned to DELIVERY_FAILED
        Parcel failedParcel = parcelRepository.findById(parcelId).orElseThrow();
        assertThat(failedParcel.getStatus()).isEqualTo(ParcelStatus.DELIVERY_FAILED);

        // Reception staff returns it back to storage rack
        ReturnToStorageRequest returnRequest = new ReturnToStorageRequest(
                society.getId(),
                staff.getId(),
                "RACK-D-01",
                PackageCondition.INTACT,
                "Returned to shelf after door lockout"
        );

        mockMvc.perform(post("/api/v1/parcels/" + parcelId + "/return-to-storage")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(returnRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED_TO_STORAGE"));

        Parcel returnedParcel = parcelRepository.findById(parcelId).orElseThrow();
        assertThat(returnedParcel.getStatus()).isEqualTo(ParcelStatus.RETURNED_TO_STORAGE);
    }

    @Test
    @DisplayName("OPEN_BOX delivery restriction prevents reception intake and scheduled doorstep delivery booking")
    void testOpenBoxRestrictionPreventsDoorstepDelivery() throws Exception {
        String staffToken = loginAndGetToken("+919100000001", "StaffPass123!", society.getId());
        String residentToken = loginAndGetToken("+919200000002", "ResidentPass123!", society.getId());

        RegisterParcelRequest registerRequest = new RegisterParcelRequest(
                society.getId(),
                unit.getId(),
                resident.getId(),
                staff.getId(),
                "TRK-OPENBOX-001",
                "Flipkart",
                "Shadowfax",
                "Fragile Smart TV",
                DeliveryRestriction.OPEN_BOX,
                "RACK-SPECIAL-01",
                PackageCondition.INTACT,
                "Open box item",
                List.of()
        );

        // 1. Reception intake must be strictly prohibited for OPEN_BOX parcels
        mockMvc.perform(post("/api/v1/parcels/intake")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Reception intake is strictly prohibited for OPEN_BOX parcels")));

        // 2. Even if an OPEN_BOX parcel exists in storage, resident cannot book it for doorstep delivery
        Parcel openBoxParcel = new Parcel(society, unit, resident, "TRK-OPENBOX-DB", "Amazon");
        openBoxParcel.setStatus(ParcelStatus.RECEIVED_AT_RECEPTION);
        openBoxParcel.setDeliveryRestriction(DeliveryRestriction.OPEN_BOX);
        openBoxParcel = parcelRepository.saveAndFlush(openBoxParcel);

        // Resident queries eligible parcels -> OPEN_BOX parcel must NOT appear
        mockMvc.perform(get("/api/v1/delivery-bookings/eligible-parcels")
                        .header("Authorization", "Bearer " + residentToken)
                        .param("societyId", society.getId().toString())
                        .param("residentId", resident.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Resident attempts to book OPEN_BOX parcel -> must be rejected with 400 Bad Request
        CreateBookingRequest bookingRequest = new CreateBookingRequest(
                society.getId(),
                resident.getId(),
                unit.getId(),
                BookingType.DOORSTEP_DELIVERY,
                slot.getId(),
                List.of(openBoxParcel.getId()),
                "Deliver please",
                "idemp-openbox-1"
        );

        mockMvc.perform(post("/api/v1/delivery-bookings")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bookingRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("restriction")));
    }
}
