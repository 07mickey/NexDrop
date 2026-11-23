package com.nexdrop.domain.parcel.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexdrop.domain.parcel.dto.DirectDeliveryConfirmRequest;
import com.nexdrop.domain.parcel.dto.ParcelIntakeRequest;
import com.nexdrop.domain.parcel.dto.PreRegisterParcelRequest;
import com.nexdrop.domain.parcel.dto.RegisterParcelRequest;
import com.nexdrop.domain.parcel.model.DeliveryRestriction;
import com.nexdrop.domain.parcel.model.PackageCondition;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Building;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
@ActiveProfiles("test")
class ParcelControllerTest {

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

    private MockMvc mockMvc;
    private Society society;
    private ApartmentUnit unit;
    private User resident;
    private User otherResident;
    private User staff;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();

        society = societyRepository.save(new Society("Orchid Woods", "OW-01", "Outer Ring Rd", "Bangalore"));
        Building building = buildingRepository.save(new Building(society, "Tower B", 8));
        unit = unitRepository.save(new ApartmentUnit(society, building, "304", 3));
        ApartmentUnit unit2 = unitRepository.save(new ApartmentUnit(society, building, "305", 3));

        resident = userRepository.save(new User(society, unit, "+919700000001", "resident@ow.com",
                "$2a$10$hash", "Vikram Malhotra", UserRole.RESIDENT));
        otherResident = userRepository.save(new User(society, unit2, "+919700000002", "other@ow.com",
                "$2a$10$hash", "Sneha Rao", UserRole.RESIDENT));
        staff = userRepository.save(new User(society, null, "+919700000003", "staff@ow.com",
                "$2a$10$hash", "Kiran Desk", UserRole.RECEPTION));
    }

    @Test
    @DisplayName("POST /api/v1/parcels/intake - Should return HTTP 201 Created with ParcelResponse on valid registration")
    void shouldRegisterReceivedParcelViaApi() throws Exception {
        RegisterParcelRequest request = new RegisterParcelRequest(
                society.getId(), unit.getId(), resident.getId(), staff.getId(),
                "AWB-HTTP-001", "Amazon", "Amazon Retail", "Kindle Reader",
                DeliveryRestriction.STANDARD, "BAY-1-SHELF-A", PackageCondition.INTACT,
                "Intake verified", List.of()
        );

        mockMvc.perform(post("/api/v1/parcels/intake")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.trackingNumber", is("AWB-HTTP-001")))
                .andExpect(jsonPath("$.status", is("RECEIVED_AT_RECEPTION")))
                .andExpect(jsonPath("$.holdingLocation", is("BAY-1-SHELF-A")))
                .andExpect(jsonPath("$.latestIntake.conditionStatus", is("INTACT")))
                .andExpect(jsonPath("$.latestIntake.holdingRack", is("BAY-1-SHELF-A")));
    }

    @Test
    @DisplayName("POST /api/v1/parcels/intake - Should return HTTP 400 Bad Request when required fields are missing")
    void shouldReturnBadRequestWhenValidationFails() throws Exception {
        RegisterParcelRequest invalidRequest = new RegisterParcelRequest(
                society.getId(), unit.getId(), resident.getId(), staff.getId(),
                "", // Blank tracking number!
                "", // Blank courier!
                null, null,
                DeliveryRestriction.STANDARD, "", // Blank holding location!
                null, // Null condition!
                null, null
        );

        mockMvc.perform(post("/api/v1/parcels/intake")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)))
                .andExpect(jsonPath("$.error", is("Bad Request")))
                .andExpect(jsonPath("$.validationErrors", hasItem(containsString("trackingNumber is required"))));
    }

    @Test
    @DisplayName("POST /api/v1/parcels/intake - Should return HTTP 400 when attempting intake of OPEN_BOX parcel")
    void shouldReturnBadRequestForRestrictedIntake() throws Exception {
        RegisterParcelRequest request = new RegisterParcelRequest(
                society.getId(), unit.getId(), resident.getId(), staff.getId(),
                "AWB-OPENBOX-HTTP", "Flipkart", "Seller", "Microwave",
                DeliveryRestriction.OPEN_BOX, "BAY-1", PackageCondition.INTACT,
                null, null
        );

        mockMvc.perform(post("/api/v1/parcels/intake")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("strictly prohibited for OPEN_BOX")));
    }

    @Test
    @DisplayName("POST /api/v1/parcels/intake - Should return HTTP 409 Conflict when duplicate active parcel exists")
    void shouldReturnConflictForDuplicateActiveParcel() throws Exception {
        RegisterParcelRequest request1 = new RegisterParcelRequest(
                society.getId(), unit.getId(), resident.getId(), staff.getId(),
                "AWB-DUP-HTTP", "Delhivery", "Seller", "Book",
                DeliveryRestriction.STANDARD, "BAY-1", PackageCondition.INTACT,
                null, null
        );

        mockMvc.perform(post("/api/v1/parcels/intake")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request1)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/parcels/intake")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status", is(409)))
                .andExpect(jsonPath("$.error", is("Conflict")))
                .andExpect(jsonPath("$.message", containsString("Active parcel already exists")));
    }

    @Test
    @DisplayName("POST /api/v1/parcels/expected - Should return HTTP 201 Created on valid pre-registration")
    void shouldPreRegisterExpectedParcelViaApi() throws Exception {
        PreRegisterParcelRequest request = new PreRegisterParcelRequest(
                society.getId(), resident.getId(), unit.getId(),
                "AWB-EXP-HTTP", "BlueDart", "Amazon", "Cookware",
                DeliveryRestriction.STANDARD, LocalDate.now().plusDays(2)
        );

        mockMvc.perform(post("/api/v1/parcels/expected")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", notNullValue()))
                .andExpect(jsonPath("$.status", is("EXPECTED")))
                .andExpect(jsonPath("$.trackingNumber", is("AWB-EXP-HTTP")));
    }

    @Test
    @DisplayName("POST /api/v1/parcels/{id}/intake - Should return HTTP 200 OK when intaking expected parcel")
    void shouldIntakeExpectedParcelViaApi() throws Exception {
        Parcel parcel = new Parcel(society, unit, resident, "AWB-INTAKE-API", "DTDC");
        parcel.setStatus(ParcelStatus.EXPECTED);
        Parcel saved = parcelRepository.save(parcel);

        ParcelIntakeRequest request = new ParcelIntakeRequest(
                society.getId(), staff.getId(), "RACK-API-1", PackageCondition.INTACT,
                "Intake completed via API", List.of()
        );

        mockMvc.perform(post("/api/v1/parcels/" + saved.getId() + "/intake")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("RECEIVED_AT_RECEPTION")))
                .andExpect(jsonPath("$.holdingLocation", is("RACK-API-1")));
    }

    @Test
    @DisplayName("POST /api/v1/parcels/{id}/confirm-direct - Should return HTTP 200 OK on resident confirmation")
    void shouldConfirmDirectDeliveryViaApi() throws Exception {
        Parcel parcel = new Parcel(society, unit, resident, "AWB-DIRECT-API", "Courier");
        parcel.setDeliveryRestriction(DeliveryRestriction.CUSTOMER_ONLY);
        parcel.setStatus(ParcelStatus.EXPECTED);
        Parcel saved = parcelRepository.save(parcel);

        DirectDeliveryConfirmRequest request = new DirectDeliveryConfirmRequest(
                society.getId(), resident.getId(), "Received at gate"
        );

        mockMvc.perform(post("/api/v1/parcels/" + saved.getId() + "/confirm-direct")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("DELIVERED_DIRECT_RESIDENT_CONFIRMED")))
                .andExpect(jsonPath("$.deliveredAt", notNullValue()));
    }

    @Test
    @DisplayName("POST /api/v1/parcels/{id}/confirm-direct - Should return HTTP 403 Forbidden for cross-resident attempt")
    void shouldReturnForbiddenWhenNonOwnerConfirmsDirectDelivery() throws Exception {
        Parcel parcel = new Parcel(society, unit, resident, "AWB-SEC-CONFIRM", "Courier");
        parcel.setStatus(ParcelStatus.EXPECTED);
        Parcel saved = parcelRepository.save(parcel);

        DirectDeliveryConfirmRequest maliciousRequest = new DirectDeliveryConfirmRequest(
                society.getId(), otherResident.getId(), "Malicious confirmation"
        );

        mockMvc.perform(post("/api/v1/parcels/" + saved.getId() + "/confirm-direct")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(maliciousRequest)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status", is(403)))
                .andExpect(jsonPath("$.error", is("Forbidden")))
                .andExpect(jsonPath("$.message", containsString("does not own parcel")));
    }

    @Test
    @DisplayName("GET /api/v1/parcels/{id} - Should return HTTP 200 for owner resident and HTTP 403 for other resident")
    void shouldEnforceResidentIsolationOnGetParcel() throws Exception {
        Parcel parcel = new Parcel(society, unit, resident, "AWB-GET-API", "BlueDart");
        parcel.setStatus(ParcelStatus.RECEIVED_AT_RECEPTION);
        parcel.setHoldingLocation("RACK-1");
        Parcel saved = parcelRepository.save(parcel);

        // Owner resident succeeds
        mockMvc.perform(get("/api/v1/parcels/" + saved.getId())
                        .param("societyId", society.getId().toString())
                        .param("userId", resident.getId().toString())
                        .param("isStaff", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(saved.getId().intValue())))
                .andExpect(jsonPath("$.trackingNumber", is("AWB-GET-API")));

        // Staff succeeds
        mockMvc.perform(get("/api/v1/parcels/" + saved.getId())
                        .param("societyId", society.getId().toString())
                        .param("userId", staff.getId().toString())
                        .param("isStaff", "true"))
                .andExpect(status().isOk());

        // Other resident gets 403 Forbidden
        mockMvc.perform(get("/api/v1/parcels/" + saved.getId())
                        .param("societyId", society.getId().toString())
                        .param("userId", otherResident.getId().toString())
                        .param("isStaff", "false"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status", is(403)));
    }

    @Test
    @DisplayName("GET /api/v1/parcels/{id} - Should return HTTP 404 Not Found for nonexistent parcel")
    void shouldReturnNotFoundForNonexistentParcel() throws Exception {
        mockMvc.perform(get("/api/v1/parcels/999999")
                        .param("societyId", society.getId().toString())
                        .param("userId", resident.getId().toString())
                        .param("isStaff", "false"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status", is(404)));
    }

    @Test
    @DisplayName("GET /api/v1/parcels/resident - Should return list of resident parcels")
    void shouldListResidentParcelsViaApi() throws Exception {
        Parcel p1 = new Parcel(society, unit, resident, "AWB-LIST-R1", "Amazon");
        Parcel p2 = new Parcel(society, unit, resident, "AWB-LIST-R2", "Flipkart");
        parcelRepository.save(p1);
        parcelRepository.save(p2);

        mockMvc.perform(get("/api/v1/parcels/resident")
                        .param("societyId", society.getId().toString())
                        .param("residentId", resident.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].trackingNumber", containsInAnyOrder("AWB-LIST-R1", "AWB-LIST-R2")));
    }

    @Test
    @DisplayName("GET /api/v1/parcels/society - Should return list of society parcels for staff")
    void shouldListSocietyParcelsForStaffViaApi() throws Exception {
        Parcel p1 = new Parcel(society, unit, resident, "AWB-SOC-1", "Amazon");
        parcelRepository.save(p1);

        mockMvc.perform(get("/api/v1/parcels/society")
                        .param("societyId", society.getId().toString())
                        .param("staffId", staff.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))));
    }

    @Test
    @DisplayName("GET /api/v1/parcels/{id}/history - Should return parcel custody history")
    void shouldGetParcelHistoryViaApi() throws Exception {
        RegisterParcelRequest reg = new RegisterParcelRequest(
                society.getId(), unit.getId(), resident.getId(), staff.getId(),
                "AWB-HIST-API", "BlueDart", "Vendor", "Item",
                DeliveryRestriction.STANDARD, "RACK-H", PackageCondition.INTACT,
                null, null
        );

        String jsonResponse = mockMvc.perform(post("/api/v1/parcels/intake")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Long parcelId = objectMapper.readTree(jsonResponse).get("id").asLong();

        mockMvc.perform(get("/api/v1/parcels/" + parcelId + "/history")
                        .param("societyId", society.getId().toString())
                        .param("userId", resident.getId().toString())
                        .param("isStaff", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].toStatus", is("RECEIVED_AT_RECEPTION")))
                .andExpect(jsonPath("$[0].actorRole", is("RECEPTION")));
    }
}
