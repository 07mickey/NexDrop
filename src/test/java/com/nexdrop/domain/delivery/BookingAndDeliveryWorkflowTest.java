package com.nexdrop.domain.delivery;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.delivery.dto.*;
import com.nexdrop.domain.delivery.model.*;
import com.nexdrop.domain.delivery.repository.*;
import com.nexdrop.domain.delivery.service.DeliveryService;
import com.nexdrop.domain.parcel.model.DeliveryRestriction;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class BookingAndDeliveryWorkflowTest {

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
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired
    private DeliverySlotRepository slotRepository;

    @Autowired
    private DeliveryBookingRepository bookingRepository;

    @Autowired
    private BookingParcelRepository bookingParcelRepository;

    @Autowired
    private DeliveryAssignmentRepository assignmentRepository;

    @Autowired
    private DeliveryAttemptRepository attemptRepository;

    @Autowired
    private HandoverOtpRepository otpRepository;

    @Autowired
    private DeliveryService deliveryService;

    private MockMvc mockMvc;

    private Society society;
    private ApartmentUnit unit1;
    private ApartmentUnit unit2;
    private User resident1;
    private User resident2;
    private User runner;
    private User staff;
    private DeliverySlot slot;
    private Parcel parcel1;
    private Parcel parcel2;
    private Parcel parcel3;

    @BeforeEach
    void setUp() {
        tearDown();
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();

        society = societyRepository.saveAndFlush(new Society("Palm Meadows", "PM-01", "Sarjapur Rd", "Bangalore"));
        Building building = buildingRepository.saveAndFlush(new Building(society, "Tower Alpha", 10));
        unit1 = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "101", 1));
        unit2 = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "102", 1));

        resident1 = userRepository.saveAndFlush(new User(society, unit1, "+919800000001", "resident1@pm.com",
                "$2a$10$hash", "Ananya Verma", UserRole.RESIDENT));
        resident2 = userRepository.saveAndFlush(new User(society, unit2, "+919800000002", "resident2@pm.com",
                "$2a$10$hash", "Rohan Mehta", UserRole.RESIDENT));
        runner = userRepository.saveAndFlush(new User(society, null, "+919800000003", "runner@pm.com",
                "$2a$10$hash", "Ramesh Kumar", UserRole.RUNNER));
        staff = userRepository.saveAndFlush(new User(society, null, "+919800000004", "staff@pm.com",
                "$2a$10$hash", "Priya Desk", UserRole.RECEPTION));

        slot = slotRepository.saveAndFlush(new DeliverySlot(
                society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 5));

        parcel1 = new Parcel(society, unit1, resident1, "TRK-001", "Amazon");
        parcel1.setStatus(ParcelStatus.RECEIVED_AT_RECEPTION);
        parcel1.setHoldingLocation("Rack A-1");
        parcel1 = parcelRepository.saveAndFlush(parcel1);

        parcel2 = new Parcel(society, unit1, resident1, "TRK-002", "BlueDart");
        parcel2.setStatus(ParcelStatus.RETURNED_TO_STORAGE);
        parcel2.setHoldingLocation("Rack B-2");
        parcel2 = parcelRepository.saveAndFlush(parcel2);

        // Parcel 3 belongs to unit2
        parcel3 = new Parcel(society, unit2, resident2, "TRK-003", "Delhivery");
        parcel3.setStatus(ParcelStatus.RECEIVED_AT_RECEPTION);
        parcel3.setHoldingLocation("Rack C-3");
        parcel3 = parcelRepository.saveAndFlush(parcel3);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM parcel_history");
        attemptRepository.deleteAll();
        otpRepository.deleteAll();
        assignmentRepository.deleteAll();
        bookingParcelRepository.deleteAll();
        bookingRepository.deleteAll();
        slotRepository.deleteAll();
        parcelRepository.deleteAll();
        userRepository.deleteAll();
        unitRepository.deleteAll();
        buildingRepository.deleteAll();
        societyRepository.deleteAll();
    }

    @Test
    @DisplayName("GET /api/v1/delivery-slots/available returns active slots with correct remaining capacity")
    void testListAvailableSlots() throws Exception {
        mockMvc.perform(get("/api/v1/delivery-slots/available")
                        .param("societyId", society.getId().toString())
                        .param("date", slot.getSlotDate().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(slot.getId().intValue())))
                .andExpect(jsonPath("$[0].capacityLimit", is(5)))
                .andExpect(jsonPath("$[0].bookedCount", is(0)))
                .andExpect(jsonPath("$[0].remainingCapacity", is(5)))
                .andExpect(jsonPath("$[0].isAvailable", is(true)));
    }

    @Test
    @DisplayName("GET /api/v1/delivery-bookings/eligible-parcels returns only resident's unbooked standard parcels")
    void testListEligibleParcels() throws Exception {
        // Create an open-box parcel for resident1 which should be excluded
        Parcel openBoxParcel = new Parcel(society, unit1, resident1, "TRK-OB", "Amazon");
        openBoxParcel.setStatus(ParcelStatus.RECEIVED_AT_RECEPTION);
        openBoxParcel.setDeliveryRestriction(DeliveryRestriction.OPEN_BOX);
        parcelRepository.save(openBoxParcel);

        mockMvc.perform(get("/api/v1/delivery-bookings/eligible-parcels")
                        .param("societyId", society.getId().toString())
                        .param("residentId", resident1.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].id", containsInAnyOrder(parcel1.getId().intValue(), parcel2.getId().intValue())));
    }

    @Test
    @DisplayName("POST /api/v1/delivery-bookings creates doorstep booking, bundles parcels, and auto-generates OTP")
    void testCreateDoorstepBooking() throws Exception {
        CreateBookingRequest request = new CreateBookingRequest(
                society.getId(),
                resident1.getId(),
                unit1.getId(),
                BookingType.DOORSTEP_DELIVERY,
                slot.getId(),
                List.of(parcel1.getId(), parcel2.getId()),
                "Leave at front door",
                "idemp-test-1"
        );

        mockMvc.perform(post("/api/v1/delivery-bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.bookingType", is("DOORSTEP_DELIVERY")))
                .andExpect(jsonPath("$.status", is("CONFIRMED")))
                .andExpect(jsonPath("$.slotId", is(slot.getId().intValue())))
                .andExpect(jsonPath("$.bundledParcels", hasSize(2)))
                .andExpect(jsonPath("$.initialHandoverOtp").isString())
                .andExpect(jsonPath("$.initialHandoverOtp", hasLength(6)));

        // Slot booked count incremented
        DeliverySlot reloadedSlot = slotRepository.findById(slot.getId()).orElseThrow();
        assertThat(reloadedSlot.getBookedCount()).isEqualTo(1);

        // Parcels are now active in booking_parcels
        assertThat(bookingParcelRepository.findByActiveParcelId(parcel1.getId())).isPresent();
        assertThat(bookingParcelRepository.findByActiveParcelId(parcel2.getId())).isPresent();
    }

    @Test
    @DisplayName("POST /api/v1/delivery-bookings creates self-pickup booking without slot requirement")
    void testCreateSelfPickupBooking() throws Exception {
        CreateBookingRequest request = new CreateBookingRequest(
                society.getId(),
                resident1.getId(),
                unit1.getId(),
                BookingType.SELF_PICKUP,
                null, // No slot required
                List.of(parcel1.getId()),
                "I will collect from reception at 5pm",
                "idemp-pickup-1"
        );

        mockMvc.perform(post("/api/v1/delivery-bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.bookingType", is("SELF_PICKUP")))
                .andExpect(jsonPath("$.status", is("CONFIRMED")))
                .andExpect(jsonPath("$.slotId").doesNotExist())
                .andExpect(jsonPath("$.initialHandoverOtp").doesNotExist());

        // Slot capacity untouched
        DeliverySlot reloadedSlot = slotRepository.findById(slot.getId()).orElseThrow();
        assertThat(reloadedSlot.getBookedCount()).isZero();
    }

    @Test
    @DisplayName("POST /api/v1/delivery-bookings with mismatched payload on same idempotency key returns 409 Conflict")
    void testMismatchedIdempotencyPayloadReturns409() throws Exception {
        CreateBookingRequest request1 = new CreateBookingRequest(
                society.getId(),
                resident1.getId(),
                unit1.getId(),
                BookingType.DOORSTEP_DELIVERY,
                slot.getId(),
                List.of(parcel1.getId()),
                "Note 1",
                "same-idemp-key"
        );

        mockMvc.perform(post("/api/v1/delivery-bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request1)))
                .andExpect(status().isCreated());

        // Tampered payload with different note
        CreateBookingRequest request2 = new CreateBookingRequest(
                society.getId(),
                resident1.getId(),
                unit1.getId(),
                BookingType.DOORSTEP_DELIVERY,
                slot.getId(),
                List.of(parcel1.getId()),
                "Tampered Note 2",
                "same-idemp-key"
        );

        mockMvc.perform(post("/api/v1/delivery-bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status", is(409)))
                .andExpect(jsonPath("$.message", containsString("mismatched request payload hash")));
    }

    @Test
    @DisplayName("GET /api/v1/delivery-bookings/{id} retrieves details and enforces resident ownership")
    void testGetBookingDetailsAndAccessControl() throws Exception {
        DeliveryBookingResponse created = deliveryService.createBooking(
                new CreateBookingRequest(society.getId(), resident1.getId(), unit1.getId(),
                        BookingType.DOORSTEP_DELIVERY, slot.getId(), List.of(parcel1.getId()), null, "key-access"), null);

        // Resident 1 can view
        mockMvc.perform(get("/api/v1/delivery-bookings/" + created.id())
                        .param("societyId", society.getId().toString())
                        .param("userId", resident1.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(created.id().intValue())));

        // Staff can view
        mockMvc.perform(get("/api/v1/delivery-bookings/" + created.id())
                        .param("societyId", society.getId().toString())
                        .param("userId", staff.getId().toString())
                        .param("isStaff", "true"))
                .andExpect(status().isOk());

        // Other resident cannot view (HTTP 403)
        mockMvc.perform(get("/api/v1/delivery-bookings/" + created.id())
                        .param("societyId", society.getId().toString())
                        .param("userId", resident2.getId().toString())
                        .param("isStaff", "false"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /api/v1/delivery-bookings/{id}/cancel atomically cancels booking and releases slot capacity")
    void testCancelBooking() throws Exception {
        DeliveryBookingResponse created = deliveryService.createBooking(
                new CreateBookingRequest(society.getId(), resident1.getId(), unit1.getId(),
                        BookingType.DOORSTEP_DELIVERY, slot.getId(), List.of(parcel1.getId()), null, "key-cancel"), null);

        assertThat(slotRepository.findById(slot.getId()).orElseThrow().getBookedCount()).isEqualTo(1);

        mockMvc.perform(post("/api/v1/delivery-bookings/" + created.id() + "/cancel")
                        .param("societyId", society.getId().toString())
                        .param("residentId", resident1.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CANCELLED")));

        // Slot capacity decremented
        assertThat(slotRepository.findById(slot.getId()).orElseThrow().getBookedCount()).isZero();

        // Bundled parcel released
        assertThat(bookingParcelRepository.findByActiveParcelId(parcel1.getId())).isEmpty();
    }

    @Test
    @DisplayName("GET /api/v1/delivery-bookings/{id}/handover-otp retrieves active OTP metadata")
    void testGetHandoverOtp() throws Exception {
        DeliveryBookingResponse created = deliveryService.createBooking(
                new CreateBookingRequest(society.getId(), resident1.getId(), unit1.getId(),
                        BookingType.DOORSTEP_DELIVERY, slot.getId(), List.of(parcel1.getId()), null, "key-otp"), null);

        mockMvc.perform(get("/api/v1/delivery-bookings/" + created.id() + "/handover-otp")
                        .param("societyId", society.getId().toString())
                        .param("residentId", resident1.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId", is(created.id().intValue())))
                .andExpect(jsonPath("$.status", is("ACTIVE")))
                .andExpect(jsonPath("$.attemptsCount", is(0)))
                .andExpect(jsonPath("$.maxAttempts", is(3)));
    }

    @Test
    @DisplayName("POST /api/v1/delivery-bookings/{id}/handover-otp/regenerate returns fresh OTP")
    void testRegenerateHandoverOtp() throws Exception {
        DeliveryBookingResponse created = deliveryService.createBooking(
                new CreateBookingRequest(society.getId(), resident1.getId(), unit1.getId(),
                        BookingType.DOORSTEP_DELIVERY, slot.getId(), List.of(parcel1.getId()), null, "key-regen"), null);

        RegenerateOtpRequest request = new RegenerateOtpRequest(society.getId(), resident1.getId(), null);

        mockMvc.perform(post("/api/v1/delivery-bookings/" + created.id() + "/handover-otp/regenerate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACTIVE")))
                .andExpect(jsonPath("$.rawOtp").isString())
                .andExpect(jsonPath("$.rawOtp", hasLength(6)));
    }

    @Test
    @DisplayName("Staff assignment: list unassigned, list eligible runners, and assign runner to booking")
    void testStaffRunnerAssignmentWorkflow() throws Exception {
        DeliveryBookingResponse booking = deliveryService.createBooking(
                new CreateBookingRequest(society.getId(), resident1.getId(), unit1.getId(),
                        BookingType.DOORSTEP_DELIVERY, slot.getId(), List.of(parcel1.getId()), null, "key-assign"), null);

        // 1. List unassigned
        mockMvc.perform(get("/api/v1/delivery-assignments/unassigned")
                        .param("societyId", society.getId().toString())
                        .param("staffId", staff.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(booking.id().intValue())));

        // 2. List eligible runners
        mockMvc.perform(get("/api/v1/delivery-assignments/eligible-runners")
                        .param("societyId", society.getId().toString())
                        .param("staffId", staff.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(runner.getId().intValue())))
                .andExpect(jsonPath("$[0].fullName", is("Ramesh Kumar")));

        // 3. Assign runner
        AssignRunnerRequest assignReq = new AssignRunnerRequest(
                society.getId(), booking.id(), runner.getId(), staff.getId());

        mockMvc.perform(post("/api/v1/delivery-assignments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(assignReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingId", is(booking.id().intValue())))
                .andExpect(jsonPath("$.runnerId", is(runner.getId().intValue())))
                .andExpect(jsonPath("$.status", is("ASSIGNED")));

        // Unassigned list is now empty
        mockMvc.perform(get("/api/v1/delivery-assignments/unassigned")
                        .param("societyId", society.getId().toString())
                        .param("staffId", staff.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("Runner delivery execution: view runs, run details, and record failure attempt")
    void testRunnerDeliveryFailureAttempt() throws Exception {
        DeliveryBookingResponse booking = deliveryService.createBooking(
                new CreateBookingRequest(society.getId(), resident1.getId(), unit1.getId(),
                        BookingType.DOORSTEP_DELIVERY, slot.getId(), List.of(parcel1.getId()), null, "key-runner-fail"), null);

        DeliveryAssignmentResponse assignment = deliveryService.assignRunner(
                new AssignRunnerRequest(society.getId(), booking.id(), runner.getId(), staff.getId()));

        // 1. Runner views assigned runs
        mockMvc.perform(get("/api/v1/runner/deliveries")
                        .param("societyId", society.getId().toString())
                        .param("runnerId", runner.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(assignment.id().intValue())));

        // 2. Runner views run details
        mockMvc.perform(get("/api/v1/runner/deliveries/" + assignment.id())
                        .param("societyId", society.getId().toString())
                        .param("runnerId", runner.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(booking.id().intValue())))
                .andExpect(jsonPath("$.bundledParcels", hasSize(1)));

        // 3. Runner records a failed attempt: RESIDENT_UNAVAILABLE
        RecordDeliveryFailureRequest failureRequest = new RecordDeliveryFailureRequest(
                society.getId(),
                assignment.id(),
                booking.id(),
                runner.getId(),
                AttemptStatus.RESIDENT_UNAVAILABLE,
                "Doorbell unanswered after 3 rings",
                List.of(new ParcelOutcomeItem(parcel1.getId(), ItemDeliveryStatus.PENDING, "Resident not home"))
        );

        mockMvc.perform(post("/api/v1/delivery-attempts/record-failure")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(failureRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attemptStatus", is("RESIDENT_UNAVAILABLE")))
                .andExpect(jsonPath("$.attemptNumber", is(1)));

        // Booking marked FAILED
        DeliveryBooking reloadedBooking = bookingRepository.findById(booking.id()).orElseThrow();
        assertThat(reloadedBooking.getStatus()).isEqualTo(BookingStatus.FAILED);
    }

    @Test
    @DisplayName("Runner delivery execution: verify OTP and complete doorstep delivery atomically")
    void testRunnerDeliveryVerifiedOtpSuccess() throws Exception {
        DeliveryBookingResponse booking = deliveryService.createBooking(
                new CreateBookingRequest(society.getId(), resident1.getId(), unit1.getId(),
                        BookingType.DOORSTEP_DELIVERY, slot.getId(), List.of(parcel1.getId()), null, "key-runner-success"), null);

        DeliveryAssignmentResponse assignment = deliveryService.assignRunner(
                new AssignRunnerRequest(society.getId(), booking.id(), runner.getId(), staff.getId()));

        String initialOtp = booking.initialHandoverOtp();
        assertThat(initialOtp).isNotNull();

        VerifyOtpAndDeliverRequest verifyRequest = new VerifyOtpAndDeliverRequest(
                society.getId(),
                assignment.id(),
                booking.id(),
                runner.getId(),
                initialOtp,
                "Handed to resident in person",
                List.of(new ParcelOutcomeItem(parcel1.getId(), ItemDeliveryStatus.DELIVERED, "Delivered intact"))
        );

        mockMvc.perform(post("/api/v1/delivery-attempts/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId", is(booking.id().intValue())))
                .andExpect(jsonPath("$.attemptStatus", is("SUCCESSFUL_HANDOVER")));

        // Verify booking completed
        DeliveryBooking completedBooking = bookingRepository.findById(booking.id()).orElseThrow();
        assertThat(completedBooking.getStatus()).isEqualTo(BookingStatus.COMPLETED);

        // Verify parcel delivered
        Parcel deliveredParcel = parcelRepository.findById(parcel1.getId()).orElseThrow();
        assertThat(deliveredParcel.getStatus()).isEqualTo(ParcelStatus.DELIVERED_TO_DOORSTEP);
    }
}
