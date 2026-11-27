package com.nexdrop.domain.user.controller;

import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Building;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.security.auth.JwtTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
@ActiveProfiles("test")
class SocietyDirectoryControllerTest {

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
    private JwtTokenService jwtTokenService;

    private MockMvc mockMvc;
    private Society society;
    private Society foreignSociety;
    private ApartmentUnit unitA304;
    private User staffUser;
    private User residentUser;
    private String staffToken;
    private String residentToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        society = societyRepository.save(new Society("Sunrise Heights", "SH-01", "Bangalore East", "Bangalore"));
        foreignSociety = societyRepository.save(new Society("Sunset Towers", "ST-02", "Bangalore West", "Bangalore"));

        Building buildingA = buildingRepository.save(new Building(society, "Tower A", 12));
        unitA304 = unitRepository.save(new ApartmentUnit(society, buildingA, "A-304", 3));

        staffUser = userRepository.save(new User(
                society, null, "+919876543210", "staff@sunrise.com",
                "$2a$10$abcdefghijklmnopqrstuvwxyz123456", "Staff Desk", UserRole.RECEPTION
        ));

        residentUser = userRepository.save(new User(
                society, unitA304, "+919876543211", "resident@sunrise.com",
                "$2a$10$abcdefghijklmnopqrstuvwxyz123456", "Amit Verma", UserRole.RESIDENT
        ));

        staffToken = jwtTokenService.generateToken(staffUser.getId(), society.getId(), UserRole.RECEPTION, staffUser.getPasswordHash());
        residentToken = jwtTokenService.generateToken(residentUser.getId(), society.getId(), UserRole.RESIDENT, residentUser.getPasswordHash());
    }

    @Test
    @DisplayName("Reception staff successfully lists society residents")
    void testListResidentsAsStaff_success() throws Exception {
        mockMvc.perform(get("/api/v1/society/residents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .param("societyId", society.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$[0].fullName", is("Amit Verma")))
                .andExpect(jsonPath("$[0].unitNumber", is("A-304")))
                .andExpect(jsonPath("$[0].buildingName", is("Tower A")));
    }

    @Test
    @DisplayName("Reception staff queries society residents with search filter")
    void testListResidentsWithQuery_success() throws Exception {
        mockMvc.perform(get("/api/v1/society/residents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .param("societyId", society.getId().toString())
                        .param("query", "304"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].unitNumber", is("A-304")));
    }

    @Test
    @DisplayName("Reception staff successfully lists society units")
    void testListUnitsAsStaff_success() throws Exception {
        mockMvc.perform(get("/api/v1/society/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .param("societyId", society.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$[0].unitNumber", is("A-304")))
                .andExpect(jsonPath("$[0].floorNumber", is(3)));
    }

    @Test
    @DisplayName("Resident role is forbidden from accessing society directory")
    void testResidentForbiddenFromDirectory() throws Exception {
        mockMvc.perform(get("/api/v1/society/residents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + residentToken)
                        .param("societyId", society.getId().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Staff access to foreign society directory is rejected")
    void testCrossSocietyDirectoryAccessForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/society/residents")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + staffToken)
                        .param("societyId", foreignSociety.getId().toString()))
                .andExpect(status().isForbidden());
    }
}
