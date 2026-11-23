package com.nexdrop.domain.user;

import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Building;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Live integration verification against MySQL 8.4.13 with ddl-auto: validate.
 * Verifies entity persistence, retrieval, and real MySQL composite foreign key enforcement.
 * Only executes when SPRING_DATASOURCE_URL is present in the environment (e.g. loaded from .env).
 */
@SpringBootTest(properties = "nexdrop.security.otp-master-key=hex:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
@Transactional
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = ".*mysql.*")
class MySqlIntegrationVerificationTest {

    @Autowired
    private SocietyRepository societyRepository;

    @Autowired
    private BuildingRepository buildingRepository;

    @Autowired
    private ApartmentUnitRepository unitRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterTransaction
    void verifyDatabaseIsClean() {
        // Assert that because each test is transactional, test fixtures were rolled back cleanly
        Integer testSocietyCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM societies WHERE code IN ('ORC-MDW-01', 'SOC-FLAT-A', 'SOC-FLAT-B', 'SOC-USER-A', 'SOC-USER-B')", Integer.class);

        assertThat(testSocietyCount).isZero();
    }

    @Test
    @DisplayName("MySQL: Should persist and retrieve full tenant hierarchy with ddl-auto: validate")
    void shouldPersistAndRetrieveFullHierarchyAgainstMySql() {
        Society society = societyRepository.save(new Society("Orchid Meadows", "ORC-MDW-01", "45 Lakeview Road", "Bengaluru"));
        assertThat(society.getId()).isNotNull();

        Building building = buildingRepository.save(new Building(society, "Tower Gold", 12));
        assertThat(building.getId()).isNotNull();

        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "502", 5));
        assertThat(unit.getId()).isNotNull();

        User resident = userRepository.save(new User(society, unit, "+919800011122", "resident@orchid.com",
                "$2a$10$hashedPwExample1234567890", "Deepa Rao", UserRole.RESIDENT));
        assertThat(resident.getId()).isNotNull();

        User staff = userRepository.save(new User(society, null, "+919800011133", "staff@orchid.com",
                "$2a$10$hashedStaffPw1234567890", "Ramesh Guard", UserRole.RECEPTION));
        assertThat(staff.getId()).isNotNull();
        assertThat(staff.getUnit()).isNull();

        // Flush and verify queries
        Optional<Society> foundSociety = societyRepository.findByCode("ORC-MDW-01");
        assertThat(foundSociety).isPresent();

        List<Building> buildings = buildingRepository.findBySocietyId(society.getId());
        assertThat(buildings).hasSize(1);
        assertThat(buildings.get(0).getName()).isEqualTo("Tower Gold");

        Optional<ApartmentUnit> foundUnit = unitRepository.findByBuildingIdAndUnitNumber(building.getId(), "502");
        assertThat(foundUnit).isPresent();

        Optional<User> foundResident = userRepository.findBySocietyIdAndPhoneNumber(society.getId(), "+919800011122");
        assertThat(foundResident).isPresent();
        assertThat(foundResident.get().getUnit()).isNotNull();
        assertThat(foundResident.get().getUnit().getId()).isEqualTo(unit.getId());
    }

    @Test
    @DisplayName("MySQL: Should enforce composite FK fk_units_building_society rejecting cross-society apartment unit")
    void shouldRejectCrossSocietyApartmentUnitOnMySql() {
        // Create Society A and Society B
        Society societyA = societyRepository.saveAndFlush(new Society("Society A", "SOC-A-01", "Road A", "Bengaluru"));
        Society societyB = societyRepository.saveAndFlush(new Society("Society B", "SOC-B-01", "Road B", "Bengaluru"));

        // Create Building in Society B
        Building buildingB = buildingRepository.saveAndFlush(new Building(societyB, "Tower B1", 10));

        // Attempt to create ApartmentUnit in Society A pointing to Building in Society B
        // MySQL fk_units_building_society FOREIGN KEY (building_id, society_id) REFERENCES buildings (id, society_id)
        // must reject this because (buildingB.id, societyA.id) does not exist in buildings!
        ApartmentUnit mismatchedUnit = new ApartmentUnit(societyA, buildingB, "101", 1);

        assertThatThrownBy(() -> {
            unitRepository.saveAndFlush(mismatchedUnit);
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("MySQL: Should enforce composite FK fk_users_unit_society rejecting cross-society user unit assignment")
    void shouldRejectCrossSocietyUserUnitOnMySql() {
        // Create Society A and Society B
        Society societyA = societyRepository.saveAndFlush(new Society("Society A2", "SOC-A-02", "Road A", "Bengaluru"));
        Society societyB = societyRepository.saveAndFlush(new Society("Society B2", "SOC-B-02", "Road B", "Bengaluru"));

        // Create Building and Unit in Society B
        Building buildingB = buildingRepository.saveAndFlush(new Building(societyB, "Tower B2", 10));
        ApartmentUnit unitB = unitRepository.saveAndFlush(new ApartmentUnit(societyB, buildingB, "202", 2));

        // Attempt to create User in Society A pointing to Unit in Society B
        // MySQL fk_users_unit_society FOREIGN KEY (unit_id, society_id) REFERENCES apartment_units (id, society_id)
        // must reject this because (unitB.id, societyA.id) does not exist in apartment_units!
        User mismatchedUser = new User(societyA, unitB, "+919777788888", "mismatch@test.com",
                "$2a$10$hashedPw", "Mismatch Resident", UserRole.RESIDENT);

        assertThatThrownBy(() -> {
            userRepository.saveAndFlush(mismatchedUser);
        }).isInstanceOf(DataIntegrityViolationException.class);
    }
}
