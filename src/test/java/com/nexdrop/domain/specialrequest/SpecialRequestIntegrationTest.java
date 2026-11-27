package com.nexdrop.domain.specialrequest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.notification.dto.NotificationResponse;
import com.nexdrop.domain.notification.service.NotificationService;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.specialrequest.dto.CreateSpecialRequestRequest;
import com.nexdrop.domain.specialrequest.dto.SpecialRequestResponse;
import com.nexdrop.domain.specialrequest.dto.UpdateSpecialRequestStatusRequest;
import com.nexdrop.domain.specialrequest.model.SpecialRequestCategory;
import com.nexdrop.domain.specialrequest.model.SpecialRequestPriority;
import com.nexdrop.domain.specialrequest.model.SpecialRequestStatus;
import com.nexdrop.domain.user.model.*;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.security.auth.JwtTokenService;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
public class SpecialRequestIntegrationTest {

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
    private ParcelRepository parcelRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    private Society societyA;
    private Society societyB;
    private User residentA1;
    private User residentA2;
    private User receptionA;
    private User receptionB;
    private Parcel parcelA1;
    private Parcel parcelA2;

    @BeforeEach
    void setUp() {
        objectMapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
        tearDown();
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        societyA = societyRepository.saveAndFlush(new Society("The Grove Residences", "GRV-01", "Varthur Rd", "Bengaluru"));
        societyB = societyRepository.saveAndFlush(new Society("Amber Heights", "AMB-01", "Ring Rd", "Bengaluru"));

        Building bA = buildingRepository.saveAndFlush(new Building(societyA, "Tower A", 12));
        ApartmentUnit uA1 = unitRepository.saveAndFlush(new ApartmentUnit(societyA, bA, "A-402", 4));
        ApartmentUnit uA2 = unitRepository.saveAndFlush(new ApartmentUnit(societyA, bA, "A-403", 4));

        Building bB = buildingRepository.saveAndFlush(new Building(societyB, "Block 1", 10));
        unitRepository.saveAndFlush(new ApartmentUnit(societyB, bB, "B-101", 1));

        residentA1 = userRepository.saveAndFlush(new User(societyA, uA1, "+919800000001", "resident1@grove.com",
                passwordEncoder.encode("Pass123!"), "Aarav Sharma", UserRole.RESIDENT));
        residentA2 = userRepository.saveAndFlush(new User(societyA, uA2, "+919800000002", "resident2@grove.com",
                passwordEncoder.encode("Pass123!"), "Priya Patel", UserRole.RESIDENT));

        receptionA = userRepository.saveAndFlush(new User(societyA, null, "+919800000004", "reception@grove.com",
                passwordEncoder.encode("Pass123!"), "Desk Officer Kumar", UserRole.RECEPTION));

        receptionB = userRepository.saveAndFlush(new User(societyB, null, "+919800000005", "reception@amber.com",
                passwordEncoder.encode("Pass123!"), "Desk Officer Ramesh", UserRole.RECEPTION));

        parcelA1 = parcelRepository.saveAndFlush(new Parcel(societyA, uA1, residentA1, "TRACK-GRV-101", "Amazon"));
        parcelA2 = parcelRepository.saveAndFlush(new Parcel(societyA, uA2, residentA2, "TRACK-GRV-102", "BlueDart"));
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM otp_access_logs");
        jdbcTemplate.update("DELETE FROM courier_otp_delegations");
        jdbcTemplate.update("DELETE FROM special_request_history");
        jdbcTemplate.update("DELETE FROM special_requests");
        jdbcTemplate.update("DELETE FROM delivery_attempts");
        jdbcTemplate.update("DELETE FROM handover_otps");
        jdbcTemplate.update("DELETE FROM delivery_assignments");
        jdbcTemplate.update("DELETE FROM booking_parcels");
        jdbcTemplate.update("DELETE FROM delivery_bookings");
        jdbcTemplate.update("DELETE FROM delivery_slots");
        jdbcTemplate.update("DELETE FROM notifications");
        jdbcTemplate.update("DELETE FROM parcel_otp_authorization_history");
        jdbcTemplate.update("DELETE FROM parcel_otp_authorizations");
        jdbcTemplate.update("DELETE FROM parcel_photos");
        jdbcTemplate.update("DELETE FROM parcel_intakes");
        jdbcTemplate.update("DELETE FROM parcel_history");
        jdbcTemplate.update("DELETE FROM parcels");
        jdbcTemplate.update("DELETE FROM staff_invitations");
        jdbcTemplate.update("DELETE FROM account_audit_logs");
        jdbcTemplate.update("DELETE FROM platform_audit_logs");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM apartment_units");
        jdbcTemplate.update("DELETE FROM buildings");
        jdbcTemplate.update("DELETE FROM societies");
    }

    @Test
    @DisplayName("Resident can create a special handling request with valid fields")
    void shouldCreateSpecialRequestSuccessfully() throws Exception {
        String token = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());

        CreateSpecialRequestRequest request = new CreateSpecialRequestRequest(
                SpecialRequestCategory.FRAGILE_HANDLING,
                "Please handle with extreme care - contains glassware.",
                parcelA1.getId(),
                SpecialRequestPriority.URGENT
        );

        mockMvc.perform(post("/api/v1/special-requests")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.category").value("FRAGILE_HANDLING"))
                .andExpect(jsonPath("$.priority").value("URGENT"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.description").value("Please handle with extreme care - contains glassware."))
                .andExpect(jsonPath("$.parcelTrackingNumber").value("TRACK-GRV-101"))
                .andExpect(jsonPath("$.residentName").value("Aarav Sharma"))
                .andExpect(jsonPath("$.unitNumber").value("A-402"));
    }

    @Test
    @DisplayName("Creation fails with 400 when description is empty")
    void shouldRejectSpecialRequestWithBlankDescription() throws Exception {
        String token = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());

        CreateSpecialRequestRequest request = new CreateSpecialRequestRequest(
                SpecialRequestCategory.FRAGILE_HANDLING,
                "",
                parcelA1.getId(),
                SpecialRequestPriority.NORMAL
        );

        mockMvc.perform(post("/api/v1/special-requests")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Resident cannot associate a parcel owned by another resident")
    void shouldRejectParcelAssociationForOtherResident() throws Exception {
        // residentA1 attempts to link parcelA2 which belongs to residentA2
        String token = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());

        CreateSpecialRequestRequest request = new CreateSpecialRequestRequest(
                SpecialRequestCategory.HEAVY_LIFT_ASSISTANCE,
                "Need help lifting this parcel",
                parcelA2.getId(),
                SpecialRequestPriority.NORMAL
        );

        mockMvc.perform(post("/api/v1/special-requests")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Resident can retrieve only their own requests")
    void shouldListOnlyResidentOwnRequests() throws Exception {
        String token1 = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());
        String token2 = jwtTokenService.generateToken(residentA2.getId(), societyA.getId(), UserRole.RESIDENT, residentA2.getPasswordHash());

        CreateSpecialRequestRequest req1 = new CreateSpecialRequestRequest(
                SpecialRequestCategory.FRAGILE_HANDLING, "Req 1", parcelA1.getId(), SpecialRequestPriority.NORMAL);
        CreateSpecialRequestRequest req2 = new CreateSpecialRequestRequest(
                SpecialRequestCategory.TEMPERATURE_SENSITIVE, "Req 2", parcelA2.getId(), SpecialRequestPriority.URGENT);

        mockMvc.perform(post("/api/v1/special-requests")
                .header("Authorization", "Bearer " + token1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req1))).andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/special-requests")
                .header("Authorization", "Bearer " + token2)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req2))).andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/special-requests/my")
                        .header("Authorization", "Bearer " + token1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].description").value("Req 1"));
    }

    @Test
    @DisplayName("Resident cannot view another resident's request details (IDOR prevention)")
    void shouldPreventCrossResidentRequestAccess() throws Exception {
        String token1 = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());
        String token2 = jwtTokenService.generateToken(residentA2.getId(), societyA.getId(), UserRole.RESIDENT, residentA2.getPasswordHash());

        CreateSpecialRequestRequest req = new CreateSpecialRequestRequest(
                SpecialRequestCategory.FRAGILE_HANDLING, "Req by Res 1", parcelA1.getId(), SpecialRequestPriority.NORMAL);

        String respStr = mockMvc.perform(post("/api/v1/special-requests")
                        .header("Authorization", "Bearer " + token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        SpecialRequestResponse created = objectMapper.readValue(respStr, SpecialRequestResponse.class);

        // residentA2 tries to view details of residentA1's request
        mockMvc.perform(get("/api/v1/special-requests/" + created.id())
                        .header("Authorization", "Bearer " + token2))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Reception from Society B cannot access or update Society A's special requests")
    void shouldEnforceCrossTenantIsolationForReception() throws Exception {
        String tokenResA = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());
        String tokenRecB = jwtTokenService.generateToken(receptionB.getId(), societyB.getId(), UserRole.RECEPTION, receptionB.getPasswordHash());

        CreateSpecialRequestRequest req = new CreateSpecialRequestRequest(
                SpecialRequestCategory.HIGH_VALUE_HOLD, "Hold in safe", parcelA1.getId(), SpecialRequestPriority.URGENT);

        String respStr = mockMvc.perform(post("/api/v1/special-requests")
                        .header("Authorization", "Bearer " + tokenResA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        SpecialRequestResponse created = objectMapper.readValue(respStr, SpecialRequestResponse.class);

        // Reception in Society B attempts to access request in Society A
        mockMvc.perform(get("/api/v1/special-requests/" + created.id())
                        .header("Authorization", "Bearer " + tokenRecB))
                .andExpect(status().isForbidden());

        // Reception in Society B attempts to update status of request in Society A
        UpdateSpecialRequestStatusRequest updateReq = new UpdateSpecialRequestStatusRequest(
                SpecialRequestStatus.ACCEPTED, "Attempting cross-tenant acceptance", null);

        mockMvc.perform(patch("/api/v1/special-requests/" + created.id() + "/status")
                        .header("Authorization", "Bearer " + tokenRecB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Complete happy-path lifecycle: PENDING -> ACCEPTED -> IN_PROGRESS -> COMPLETED with notifications & history")
    void shouldExecuteFullHappyPathLifecycle() throws Exception {
        String resToken = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());
        String recToken = jwtTokenService.generateToken(receptionA.getId(), societyA.getId(), UserRole.RECEPTION, receptionA.getPasswordHash());

        // 1. Submit Request
        CreateSpecialRequestRequest createReq = new CreateSpecialRequestRequest(
                SpecialRequestCategory.TEMPERATURE_SENSITIVE,
                "Medicine requires refrigeration at 4°C immediately upon arrival.",
                parcelA1.getId(),
                SpecialRequestPriority.URGENT
        );

        String createResp = mockMvc.perform(post("/api/v1/special-requests")
                        .header("Authorization", "Bearer " + resToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();

        Long requestId = objectMapper.readValue(createResp, SpecialRequestResponse.class).id();

        // 2. Reception lists inbox and sees the pending request
        mockMvc.perform(get("/api/v1/special-requests?status=PENDING")
                        .header("Authorization", "Bearer " + recToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(requestId));

        // 3. Reception accepts request
        UpdateSpecialRequestStatusRequest acceptReq = new UpdateSpecialRequestStatusRequest(
                SpecialRequestStatus.ACCEPTED, "Parcel placed in front desk refrigeration unit.", null);

        mockMvc.perform(patch("/api/v1/special-requests/" + requestId + "/status")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(acceptReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.assignedStaffName").value("Desk Officer Kumar"));

        // 4. Reception moves to IN_PROGRESS
        UpdateSpecialRequestStatusRequest inProgressReq = new UpdateSpecialRequestStatusRequest(
                SpecialRequestStatus.IN_PROGRESS, "Cold bag prepared for runner dispatch.", null);

        mockMvc.perform(patch("/api/v1/special-requests/" + requestId + "/status")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inProgressReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        // 5. Reception marks COMPLETED
        UpdateSpecialRequestStatusRequest completeReq = new UpdateSpecialRequestStatusRequest(
                SpecialRequestStatus.COMPLETED, "Handed over safely with temperature maintained.", null);

        mockMvc.perform(patch("/api/v1/special-requests/" + requestId + "/status")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(completeReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // 6. Verify full history timeline
        mockMvc.perform(get("/api/v1/special-requests/" + requestId + "/history")
                        .header("Authorization", "Bearer " + resToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].newStatus").value("PENDING"))
                .andExpect(jsonPath("$[1].newStatus").value("ACCEPTED"))
                .andExpect(jsonPath("$[2].newStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$[3].newStatus").value("COMPLETED"));

        // 7. Verify resident received notifications
        List<NotificationResponse> notifications = notificationService.getUserNotifications(societyA.getId(), residentA1.getId());
        assertThat(notifications).hasSize(4); // submitted, accepted, in_progress, completed
        assertThat(notifications.get(0).title()).contains("Completed");
    }

    @Test
    @DisplayName("Rejection lifecycle: Requires rejection reason; rejects invalid direct completion")
    void shouldEnforceRejectionValidationAndInvalidTransitions() throws Exception {
        String resToken = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());
        String recToken = jwtTokenService.generateToken(receptionA.getId(), societyA.getId(), UserRole.RECEPTION, receptionA.getPasswordHash());

        CreateSpecialRequestRequest createReq = new CreateSpecialRequestRequest(
                SpecialRequestCategory.CUSTOM_INSPECTION, "Inspect box", parcelA1.getId(), SpecialRequestPriority.NORMAL
        );

        String createResp = mockMvc.perform(post("/api/v1/special-requests")
                        .header("Authorization", "Bearer " + resToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Long requestId = objectMapper.readValue(createResp, SpecialRequestResponse.class).id();

        // 1. Invalid jump from PENDING to COMPLETED should fail with 400
        UpdateSpecialRequestStatusRequest invalidComplete = new UpdateSpecialRequestStatusRequest(
                SpecialRequestStatus.COMPLETED, "Trying to jump ahead", null);

        mockMvc.perform(patch("/api/v1/special-requests/" + requestId + "/status")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidComplete)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cannot complete request from status: PENDING (must be IN_PROGRESS or ACCEPTED)"));

        // 2. Rejecting without a rejection reason should fail with 400
        UpdateSpecialRequestStatusRequest rejectNoReason = new UpdateSpecialRequestStatusRequest(
                SpecialRequestStatus.REJECTED, null, null);

        mockMvc.perform(patch("/api/v1/special-requests/" + requestId + "/status")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rejectNoReason)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A rejection reason is mandatory when declining a special request"));

        // 3. Rejecting with reason should succeed
        UpdateSpecialRequestStatusRequest rejectWithReason = new UpdateSpecialRequestStatusRequest(
                SpecialRequestStatus.REJECTED, "Staff cannot open sealed parcels per community bylaws.",
                "Staff cannot open sealed parcels per community bylaws.");

        mockMvc.perform(patch("/api/v1/special-requests/" + requestId + "/status")
                        .header("Authorization", "Bearer " + recToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rejectWithReason)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Staff cannot open sealed parcels per community bylaws."));
    }

    @Test
    @DisplayName("Resident can cancel their own pending request")
    void shouldAllowResidentCancellation() throws Exception {
        String resToken = jwtTokenService.generateToken(residentA1.getId(), societyA.getId(), UserRole.RESIDENT, residentA1.getPasswordHash());

        CreateSpecialRequestRequest createReq = new CreateSpecialRequestRequest(
                SpecialRequestCategory.OTHER_SPECIAL_CARE, "Please hold until 6pm", parcelA1.getId(), SpecialRequestPriority.NORMAL
        );

        String createResp = mockMvc.perform(post("/api/v1/special-requests")
                        .header("Authorization", "Bearer " + resToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Long requestId = objectMapper.readValue(createResp, SpecialRequestResponse.class).id();

        mockMvc.perform(patch("/api/v1/special-requests/" + requestId + "/cancel")
                        .header("Authorization", "Bearer " + resToken)
                        .param("reason", "I reached home early, no longer needed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.staffNotes").value("Cancelled by resident: I reached home early, no longer needed"));
    }
}
