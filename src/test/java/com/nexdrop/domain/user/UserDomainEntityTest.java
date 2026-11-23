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
import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
@ActiveProfiles("test")
class UserDomainEntityTest {

    @Autowired
    private SocietyRepository societyRepository;

    @Autowired
    private BuildingRepository buildingRepository;

    @Autowired
    private ApartmentUnitRepository unitRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("Should persist and retrieve Society with audit timestamps")
    void shouldPersistAndRetrieveSociety() {
        Society society = new Society("Palm Grove Residency", "PALM-GRV-01", "100 Palm Road", "Bengaluru");
        Society saved = societyRepository.save(society);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.isActive()).isTrue();

        Optional<Society> found = societyRepository.findByCode("PALM-GRV-01");
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("Palm Grove Residency");
        assertThat(societyRepository.existsByCode("PALM-GRV-01")).isTrue();
        assertThat(societyRepository.existsByCode("NON-EXISTENT")).isFalse();
    }

    @Test
    @DisplayName("Should persist and retrieve Building belonging to Society")
    void shouldPersistAndRetrieveBuilding() {
        Society society = societyRepository.save(new Society("Palm Grove", "PALM-02", "100 Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Tower A", 15));

        assertThat(building.getId()).isNotNull();
        assertThat(building.getSociety().getId()).isEqualTo(society.getId());
        assertThat(building.getTotalFloors()).isEqualTo(15);
        assertThat(building.getCreatedAt()).isNotNull();
        assertThat(building.getUpdatedAt()).isNotNull();

        List<Building> buildings = buildingRepository.findBySocietyId(society.getId());
        assertThat(buildings).hasSize(1);
        assertThat(buildings.get(0).getName()).isEqualTo("Tower A");

        Optional<Building> byName = buildingRepository.findBySocietyIdAndName(society.getId(), "Tower A");
        assertThat(byName).isPresent();
        assertThat(buildingRepository.existsBySocietyIdAndName(society.getId(), "Tower A")).isTrue();
        assertThat(buildingRepository.existsBySocietyIdAndName(society.getId(), "Tower B")).isFalse();
    }

    @Test
    @DisplayName("Should persist and retrieve ApartmentUnit belonging to Building and Society")
    void shouldPersistAndRetrieveApartmentUnit() {
        Society society = societyRepository.save(new Society("Palm Grove", "PALM-03", "100 Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Block 1", 10));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "304", 3));

        assertThat(unit.getId()).isNotNull();
        assertThat(unit.getUnitNumber()).isEqualTo("304");
        assertThat(unit.getFloorNumber()).isEqualTo(3);
        assertThat(unit.getBuilding().getId()).isEqualTo(building.getId());
        assertThat(unit.getSociety().getId()).isEqualTo(society.getId());
        assertThat(unit.getCreatedAt()).isNotNull();

        Optional<ApartmentUnit> byUnit = unitRepository.findByBuildingIdAndUnitNumber(building.getId(), "304");
        assertThat(byUnit).isPresent();

        Optional<ApartmentUnit> byIdAndSociety = unitRepository.findByIdAndSocietyId(unit.getId(), society.getId());
        assertThat(byIdAndSociety).isPresent();

        List<ApartmentUnit> bySociety = unitRepository.findBySocietyId(society.getId());
        assertThat(bySociety).hasSize(1);

        List<ApartmentUnit> byBuilding = unitRepository.findByBuildingId(building.getId());
        assertThat(byBuilding).hasSize(1);
    }

    @Test
    @DisplayName("Should persist Resident user with associated unit")
    void shouldPersistResidentUserWithUnit() {
        Society society = societyRepository.save(new Society("Palm Grove", "PALM-04", "100 Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Block 2", 8));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "101", 1));

        User resident = new User(society, unit, "+919876543210", "resident@palmgrove.com",
                "$2a$10$hashedPasswordValueForResidentUser1234567890", "Aarav Sharma", UserRole.RESIDENT);
        User savedResident = userRepository.save(resident);

        assertThat(savedResident.getId()).isNotNull();
        assertThat(savedResident.getRole()).isEqualTo(UserRole.RESIDENT);
        assertThat(savedResident.getUnit()).isNotNull();
        assertThat(savedResident.getUnit().getId()).isEqualTo(unit.getId());
        assertThat(savedResident.getSociety().getId()).isEqualTo(society.getId());
        assertThat(savedResident.isActive()).isTrue();
        assertThat(savedResident.getCreatedAt()).isNotNull();
        assertThat(savedResident.getUpdatedAt()).isNotNull();

        // toString security check: passwordHash must not be exposed
        String toStringOutput = savedResident.toString();
        assertThat(toStringOutput).doesNotContain("hashedPasswordValueForResidentUser");
        assertThat(toStringOutput).contains("Aarav Sharma");
        assertThat(toStringOutput).contains("+919876543210");

        Optional<User> byPhone = userRepository.findBySocietyIdAndPhoneNumber(society.getId(), "+919876543210");
        assertThat(byPhone).isPresent();
        assertThat(byPhone.get().getFullName()).isEqualTo("Aarav Sharma");

        Optional<User> byEmail = userRepository.findBySocietyIdAndEmail(society.getId(), "resident@palmgrove.com");
        assertThat(byEmail).isPresent();

        List<User> residents = userRepository.findBySocietyIdAndRole(society.getId(), UserRole.RESIDENT);
        assertThat(residents).hasSize(1);

        List<User> byUnitUsers = userRepository.findByUnitId(unit.getId());
        assertThat(byUnitUsers).hasSize(1);
    }

    @Test
    @DisplayName("Should persist Staff and Admin users with null unit assignment")
    void shouldPersistStaffAndAdminUsersWithNullUnit() {
        Society society = societyRepository.save(new Society("Palm Grove", "PALM-05", "100 Road", "Bengaluru"));

        User reception = new User(society, null, "+919123456781", "reception@palmgrove.com",
                "$2a$10$hashedReceptionPw1234567890", "Reception Desk 1", UserRole.RECEPTION);
        User runner = new User(society, null, "+919123456782", null,
                "$2a$10$hashedRunnerPw1234567890", "Runner Vikram", UserRole.RUNNER);
        User admin = new User(society, null, "+919123456783", "admin@palmgrove.com",
                "$2a$10$hashedAdminPw1234567890", "Admin Manager", UserRole.ADMIN);

        userRepository.saveAll(List.of(reception, runner, admin));

        List<User> receptionList = userRepository.findBySocietyIdAndRole(society.getId(), UserRole.RECEPTION);
        assertThat(receptionList).hasSize(1);
        assertThat(receptionList.get(0).getUnit()).isNull();

        List<User> runnerList = userRepository.findBySocietyIdAndRole(society.getId(), UserRole.RUNNER);
        assertThat(runnerList).hasSize(1);
        assertThat(runnerList.get(0).getEmail()).isNull();
        assertThat(runnerList.get(0).getUnit()).isNull();

        List<User> adminList = userRepository.findBySocietyIdAndRole(society.getId(), UserRole.ADMIN);
        assertThat(adminList).hasSize(1);
        assertThat(adminList.get(0).getUnit()).isNull();
    }

    @Test
    @DisplayName("Should enforce unique society code")
    void shouldEnforceUniqueSocietyCode() {
        societyRepository.save(new Society("Society A", "UNIQUE-CODE", "Addr 1", "City"));

        Society duplicate = new Society("Society B", "UNIQUE-CODE", "Addr 2", "City");
        assertThatThrownBy(() -> {
            societyRepository.saveAndFlush(duplicate);
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Should enforce unique building name per society")
    void shouldEnforceUniqueBuildingNamePerSociety() {
        Society society = societyRepository.save(new Society("Palm Grove", "PALM-06", "100 Road", "Bengaluru"));
        buildingRepository.saveAndFlush(new Building(society, "Tower A", 5));

        Building duplicate = new Building(society, "Tower A", 10);
        assertThatThrownBy(() -> {
            buildingRepository.saveAndFlush(duplicate);
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Should enforce unique phone number per society")
    void shouldEnforceUniquePhoneNumberPerSociety() {
        Society society = societyRepository.save(new Society("Palm Grove", "PALM-07", "100 Road", "Bengaluru"));

        userRepository.saveAndFlush(new User(society, null, "+919999988888", "u1@test.com", "hash", "User 1", UserRole.ADMIN));

        User duplicatePhoneUser = new User(society, null, "+919999988888", "u2@test.com", "hash", "User 2", UserRole.RECEPTION);
        assertThatThrownBy(() -> {
            userRepository.saveAndFlush(duplicatePhoneUser);
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Should verify two different transient instances are not equal")
    void shouldVerifyTransientInstancesAreNotEqual() {
        Society s1 = new Society("Society 1", "TRANS-1", "Addr 1", "City");
        Society s2 = new Society("Society 2", "TRANS-2", "Addr 2", "City");

        assertThat(s1).isNotEqualTo(s2);
        assertThat(s1).isEqualTo(s1);
        assertThat(s2).isEqualTo(s2);
        assertThat(s1.hashCode()).isEqualTo(Society.class.hashCode());
        assertThat(s2.hashCode()).isEqualTo(Society.class.hashCode());
    }

    @Test
    @DisplayName("Should verify two persisted instances representing the same database row are equal with matching hashCode")
    void shouldVerifyPersistedInstancesSameRowAreEqualWithSameHashCode() {
        Society society = societyRepository.saveAndFlush(new Society("Palm Grove", "PALM-EQ", "100 Road", "Bengaluru"));
        Long societyId = society.getId();

        entityManager.detach(society);

        Optional<Society> reloaded = societyRepository.findById(societyId);
        assertThat(reloaded).isPresent();

        assertThat(society).isEqualTo(reloaded.get());
        assertThat(reloaded.get()).isEqualTo(society);
        assertThat(society.hashCode()).isEqualTo(reloaded.get().hashCode());
        assertThat(society.hashCode()).isEqualTo(Society.class.hashCode());
    }

    @Test
    @DisplayName("Should verify hashCode remains consistent when entity transitions from transient to persisted")
    void shouldVerifyHashCodeConsistencyAcrossTransientAndPersistedLifecycle() {
        Society transientSociety = new Society("Palm Transient", "TRANS-LC", "Addr", "City");
        int initialHashCode = transientSociety.hashCode();

        Set<Society> societySet = new HashSet<>();
        societySet.add(transientSociety);
        assertThat(societySet).contains(transientSociety);

        Society persistedSociety = societyRepository.saveAndFlush(transientSociety);

        assertThat(persistedSociety.getId()).isNotNull();
        assertThat(persistedSociety.hashCode()).isEqualTo(initialHashCode);
        assertThat(persistedSociety.hashCode()).isEqualTo(Society.class.hashCode());
        assertThat(societySet).contains(persistedSociety);
    }

    @Test
    @DisplayName("Should verify Hibernate proxy equality and hashCode compatibility with EntityManager.getReference")
    void shouldVerifyHibernateProxyEqualityAndHashCodeCompatibility() {
        Society society = societyRepository.saveAndFlush(new Society("Proxy Society", "PRX-01", "Proxy Road", "Bengaluru"));
        Long societyId = society.getId();

        Building building = buildingRepository.saveAndFlush(new Building(society, "Tower Proxy", 10));
        Long buildingId = building.getId();

        ApartmentUnit unit = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "P-101", 1));
        Long unitId = unit.getId();

        User user = userRepository.saveAndFlush(new User(society, unit, "+919555544444", "proxy@test.com", "hash", "Proxy User", UserRole.RESIDENT));
        Long userId = user.getId();

        entityManager.clear();

        // 1. Obtain Hibernate proxies using getReference and verify they start uninitialized
        Society societyProxy = entityManager.getReference(Society.class, societyId);
        Building buildingProxy = entityManager.getReference(Building.class, buildingId);
        ApartmentUnit unitProxy = entityManager.getReference(ApartmentUnit.class, unitId);
        User userProxy = entityManager.getReference(User.class, userId);

        assertThat(Hibernate.isInitialized(societyProxy)).isFalse();
        assertThat(Hibernate.isInitialized(buildingProxy)).isFalse();
        assertThat(Hibernate.isInitialized(unitProxy)).isFalse();
        assertThat(Hibernate.isInitialized(userProxy)).isFalse();

        // 2. Verify hash codes equal the persistent class literal hash codes
        assertThat(societyProxy.hashCode()).isEqualTo(Society.class.hashCode());
        assertThat(buildingProxy.hashCode()).isEqualTo(Building.class.hashCode());
        assertThat(unitProxy.hashCode()).isEqualTo(ApartmentUnit.class.hashCode());
        assertThat(userProxy.hashCode()).isEqualTo(User.class.hashCode());

        // 3. Verify equality between entity and proxy
        Society loadedSociety = societyRepository.findById(societyId).orElseThrow();
        assertThat(societyProxy).isEqualTo(loadedSociety);
        assertThat(loadedSociety).isEqualTo(societyProxy);

        // 4. Verify hash-based collection behavior: Set correctly identifies membership and avoids duplicates
        Set<Society> set = new HashSet<>();
        set.add(societyProxy);
        assertThat(set).contains(loadedSociety);
        assertThat(set.add(loadedSociety)).isFalse();
        assertThat(set).hasSize(1);
    }
}
