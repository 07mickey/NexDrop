package com.nexdrop.domain.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.notification.model.NotificationType;
import com.nexdrop.domain.notification.repository.NotificationRepository;
import com.nexdrop.domain.notification.service.NotificationService;
import com.nexdrop.domain.notification.sse.SseConnectionManager;
import com.nexdrop.domain.notification.sse.SseTicketService;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
public class NotificationSseIntegrationTest {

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
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private SseTicketService sseTicketService;

    @Autowired
    private SseConnectionManager sseConnectionManager;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    private Society societyA;
    private Building towerA;
    private ApartmentUnit unit101;
    private User residentUser;
    private User receptionUser;
    private String residentToken;
    private String receptionToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        societyA = societyRepository.saveAndFlush(new Society("The Grove Residences", "GRV-01", "Varthur Rd", "Bengaluru"));
        towerA = buildingRepository.saveAndFlush(new Building(societyA, "Tower A", 12));
        unit101 = unitRepository.saveAndFlush(new ApartmentUnit(societyA, towerA, "A-101", 1));

        residentUser = userRepository.saveAndFlush(new User(
                societyA, unit101, "+919900000001", "resident@grove.com",
                passwordEncoder.encode("Pass123!"), "Vikram Mehta", UserRole.RESIDENT
        ));

        receptionUser = userRepository.saveAndFlush(new User(
                societyA, null, "+919900000002", "reception@grove.com",
                passwordEncoder.encode("Pass123!"), "Desk Officer Kumar", UserRole.RECEPTION
        ));

        residentToken = jwtTokenService.generateToken(residentUser.getId(), societyA.getId(), UserRole.RESIDENT);
        receptionToken = jwtTokenService.generateToken(receptionUser.getId(), societyA.getId(), UserRole.RECEPTION);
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
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM apartment_units");
        jdbcTemplate.update("DELETE FROM buildings");
        jdbcTemplate.update("DELETE FROM societies");
    }

    @Test
    @DisplayName("Authenticated user can generate a short-lived single-use SSE ticket")
    void shouldGenerateSingleUseTicketSuccessfully() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/notifications/stream/ticket")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket").isString())
                .andExpect(jsonPath("$.expiresInSeconds").value(60))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        Map<?, ?> map = objectMapper.readValue(responseBody, Map.class);
        String ticket = (String) map.get("ticket");

        assertThat(ticket).isNotBlank();
    }

    @Test
    @DisplayName("Unauthenticated request to ticket endpoint is rejected with 401")
    void shouldRejectTicketRequestWithoutAuth() throws Exception {
        mockMvc.perform(post("/api/v1/notifications/stream/ticket"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Stream connection without ticket or Bearer is rejected with 401")
    void shouldRejectStreamWithoutTicketOrAuth() throws Exception {
        mockMvc.perform(get("/api/v1/notifications/stream"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Stream connection with invalid ticket is rejected with 401")
    void shouldRejectStreamWithInvalidTicket() throws Exception {
        mockMvc.perform(get("/api/v1/notifications/stream")
                        .param("ticket", "completely-invalid-nonexistent-ticket"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Stream connection with valid single-use ticket succeeds and starts async stream")
    void shouldConnectStreamWithValidTicket() throws Exception {
        // 1. Generate ticket
        MvcResult ticketResult = mockMvc.perform(post("/api/v1/notifications/stream/ticket")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andReturn();

        Map<?, ?> ticketMap = objectMapper.readValue(ticketResult.getResponse().getContentAsString(), Map.class);
        String ticket = (String) ticketMap.get("ticket");

        // 2. Connect with ticket
        MvcResult streamResult = mockMvc.perform(get("/api/v1/notifications/stream")
                        .param("ticket", ticket))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();

        assertThat(streamResult.getRequest().isAsyncStarted()).isTrue();
    }

    @Test
    @DisplayName("Ticket cannot be reused once consumed (single-use invariant)")
    void shouldPreventTicketReuse() throws Exception {
        // 1. Generate ticket
        MvcResult ticketResult = mockMvc.perform(post("/api/v1/notifications/stream/ticket")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andReturn();

        Map<?, ?> ticketMap = objectMapper.readValue(ticketResult.getResponse().getContentAsString(), Map.class);
        String ticket = (String) ticketMap.get("ticket");

        // 2. First connection succeeds
        mockMvc.perform(get("/api/v1/notifications/stream")
                        .param("ticket", ticket))
                .andExpect(status().isOk());

        // 3. Second connection with same ticket MUST fail with 401
        mockMvc.perform(get("/api/v1/notifications/stream")
                        .param("ticket", ticket))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Mark all notifications as read updates unread count to zero")
    void shouldMarkAllNotificationsAsRead() throws Exception {
        // Create 3 unread notifications for resident
        notificationService.createNotification(
                societyA, residentUser, null,
                NotificationType.SPECIAL_REQUEST_SUBMITTED, "Alert 1", "Message 1"
        );
        notificationService.createNotification(
                societyA, residentUser, null,
                NotificationType.SPECIAL_REQUEST_ACCEPTED, "Alert 2", "Message 2"
        );
        notificationService.createNotification(
                societyA, residentUser, null,
                NotificationType.PARCEL_ARRIVED, "Alert 3", "Message 3"
        );

        // Verify unread count is 3
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(3));

        // Call read-all endpoint
        mockMvc.perform(patch("/api/v1/notifications/read-all")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markedCount").value(3))
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        // Verify unread count is now 0
        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
    }
}
