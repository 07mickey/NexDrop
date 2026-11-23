package com.nexdrop.domain.parcel;

import com.nexdrop.domain.parcel.model.IntakeType;
import com.nexdrop.domain.parcel.model.PackageCondition;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelHistory;
import com.nexdrop.domain.parcel.model.ParcelIntake;
import com.nexdrop.domain.parcel.model.ParcelPhoto;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.model.PhotoType;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelIntakeRepository;
import com.nexdrop.domain.parcel.repository.ParcelPhotoRepository;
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
 * Verifies Parcel, ParcelIntake, ParcelPhoto, ParcelHistory persistence, retrieval,
 * and real MySQL composite foreign key enforcement (C1 invariants).
 * Only executes when SPRING_DATASOURCE_URL is present in the environment (e.g. loaded from .env).
 */
@SpringBootTest(properties = "nexdrop.security.otp-master-key=hex:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
@Transactional
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = ".*mysql.*")
class MySqlParcelIntegrationVerificationTest {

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
    private ParcelIntakeRepository intakeRepository;

    @Autowired
    private ParcelPhotoRepository photoRepository;

    @Autowired
    private ParcelHistoryRepository historyRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterTransaction
    void verifyDatabaseIsClean() {
        // Assert that because each test is transactional, test fixtures were rolled back cleanly
        Integer testSocietyCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM societies WHERE code IN ('AMB-01', 'SOC-PARCEL-A', 'SOC-PARCEL-B', 'SOC-INTAKE-A', 'SOC-INTAKE-B', 'SOC-PHOTO-A')", Integer.class);
        Integer testParcelCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM parcels WHERE tracking_number IN ('TRACK-MYSQL-1', 'TRACK-MIS-1', 'TRACK-B-1', 'TRACK-P1', 'TRACK-P2')", Integer.class);

        assertThat(testSocietyCount).isZero();
        assertThat(testParcelCount).isZero();
    }

    @Test
    @DisplayName("MySQL: Should persist and retrieve complete parcel lifecycle hierarchy with ddl-auto: validate")
    void shouldPersistAndRetrieveParcelHierarchyAgainstMySql() {
        Society society = societyRepository.save(new Society("Amber Court", "AMB-01", "77 Amber St", "Hyderabad"));
        Building building = buildingRepository.save(new Building(society, "Wing C", 8));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "301", 3));
        User resident = userRepository.save(new User(society, unit, "+919811122233", "resident@amber.com",
                "$2a$10$hashedPw", "Pooja Reddy", UserRole.RESIDENT));
        User staff = userRepository.save(new User(society, null, "+919811122244", "staff@amber.com",
                "$2a$10$hashedPw", "Kiran Desk", UserRole.RECEPTION));

        Parcel parcel = parcelRepository.save(new Parcel(society, unit, resident, "TRACK-MYSQL-1", "BlueDart"));
        ParcelIntake intake = intakeRepository.save(new ParcelIntake(society, parcel, staff,
                IntakeType.INITIAL_RECEIPT, PackageCondition.INTACT, "RACK-M1"));
        ParcelPhoto photo = photoRepository.save(new ParcelPhoto(society, parcel, intake,
                PhotoType.INTAKE_CONDITION, "uploads/parcel-photos/p1.jpg", "p1.jpg", 204800L,
                "image/jpeg", "a591a6d40bf420404a011733cfb7b190d62c65bf0bcda32b57b277d9ad9f146e"));
        ParcelHistory history = historyRepository.save(new ParcelHistory(society, parcel, null,
                ParcelStatus.EXPECTED, resident, UserRole.RESIDENT, "Parcel registered"));

        // Verify retrieval
        Optional<Parcel> foundParcel = parcelRepository.findByIdAndSocietyId(parcel.getId(), society.getId());
        assertThat(foundParcel).isPresent();
        assertThat(foundParcel.get().getTrackingNumber()).isEqualTo("TRACK-MYSQL-1");

        List<ParcelIntake> intakes = intakeRepository.findBySocietyIdAndParcelId(society.getId(), parcel.getId());
        assertThat(intakes).hasSize(1);
        assertThat(intakes.get(0).getHoldingRack()).isEqualTo("RACK-M1");

        List<ParcelPhoto> photos = photoRepository.findBySocietyIdAndParcelId(society.getId(), parcel.getId());
        assertThat(photos).hasSize(1);
        assertThat(photos.get(0).getOriginalFilename()).isEqualTo("p1.jpg");

        List<ParcelHistory> historyList = historyRepository
                .findBySocietyIdAndParcelIdOrderByCreatedAtAsc(society.getId(), parcel.getId());
        assertThat(historyList).hasSize(1);
        assertThat(historyList.get(0).getToStatus()).isEqualTo(ParcelStatus.EXPECTED);
    }

    @Test
    @DisplayName("MySQL: Should enforce composite FK fk_parcels_unit_society rejecting cross-society parcel unit")
    void shouldRejectCrossSocietyParcelUnitOnMySql() {
        Society societyA = societyRepository.saveAndFlush(new Society("Soc A", "SOC-PARCEL-A", "Addr A", "City"));
        Society societyB = societyRepository.saveAndFlush(new Society("Soc B", "SOC-PARCEL-B", "Addr B", "City"));

        Building buildingB = buildingRepository.saveAndFlush(new Building(societyB, "Tower B", 5));
        ApartmentUnit unitB = unitRepository.saveAndFlush(new ApartmentUnit(societyB, buildingB, "101", 1));

        User residentA = userRepository.saveAndFlush(new User(societyA, null, "+919100010001", "resA@test.com",
                "$2a$10$hash", "Res A", UserRole.RESIDENT));

        // Attempt to create Parcel in Society A pointing to Unit in Society B
        // fk_parcels_unit_society FOREIGN KEY (unit_id, society_id) REFERENCES apartment_units (id, society_id)
        Parcel mismatchedParcel = new Parcel(societyA, unitB, residentA, "TRACK-MIS-1", "Courier");

        assertThatThrownBy(() -> {
            parcelRepository.saveAndFlush(mismatchedParcel);
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("MySQL: Should enforce composite FK fk_intakes_parcel_society rejecting cross-society parcel intake")
    void shouldRejectCrossSocietyIntakeParcelOnMySql() {
        Society societyA = societyRepository.saveAndFlush(new Society("Soc A2", "SOC-INTAKE-A", "Addr A", "City"));
        Society societyB = societyRepository.saveAndFlush(new Society("Soc B2", "SOC-INTAKE-B", "Addr B", "City"));

        Building buildingB = buildingRepository.saveAndFlush(new Building(societyB, "Tower B2", 5));
        ApartmentUnit unitB = unitRepository.saveAndFlush(new ApartmentUnit(societyB, buildingB, "102", 1));
        User residentB = userRepository.saveAndFlush(new User(societyB, unitB, "+919100010002", "resB@test.com",
                "$2a$10$hash", "Res B", UserRole.RESIDENT));
        Parcel parcelB = parcelRepository.saveAndFlush(new Parcel(societyB, unitB, residentB, "TRACK-B-1", "Courier"));

        User staffA = userRepository.saveAndFlush(new User(societyA, null, "+919100010003", "staffA@test.com",
                "$2a$10$hash", "Staff A", UserRole.RECEPTION));

        // Attempt to create ParcelIntake in Society A pointing to Parcel in Society B
        // fk_intakes_parcel_society FOREIGN KEY (parcel_id, society_id) REFERENCES parcels (id, society_id)
        ParcelIntake mismatchedIntake = new ParcelIntake(societyA, parcelB, staffA,
                IntakeType.INITIAL_RECEIPT, PackageCondition.INTACT, "RACK-X");

        assertThatThrownBy(() -> {
            intakeRepository.saveAndFlush(mismatchedIntake);
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("MySQL: Should enforce composite FK fk_photos_intake_parcel_society rejecting cross-parcel photo intake linkage (C1)")
    void shouldRejectCrossParcelPhotoIntakeOnMySql() {
        Society society = societyRepository.saveAndFlush(new Society("Soc A3", "SOC-PHOTO-A", "Addr A", "City"));
        Building building = buildingRepository.saveAndFlush(new Building(society, "Tower A3", 5));
        ApartmentUnit unit = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "103", 1));
        User resident = userRepository.saveAndFlush(new User(society, unit, "+919100010004", "resA3@test.com",
                "$2a$10$hash", "Res A3", UserRole.RESIDENT));
        User staff = userRepository.saveAndFlush(new User(society, null, "+919100010005", "staffA3@test.com",
                "$2a$10$hash", "Staff A3", UserRole.RECEPTION));

        Parcel parcel1 = parcelRepository.saveAndFlush(new Parcel(society, unit, resident, "TRACK-P1", "Courier"));
        Parcel parcel2 = parcelRepository.saveAndFlush(new Parcel(society, unit, resident, "TRACK-P2", "Courier"));

        // Intake belongs to parcel 2
        ParcelIntake intakeForParcel2 = intakeRepository.saveAndFlush(new ParcelIntake(society, parcel2, staff,
                IntakeType.INITIAL_RECEIPT, PackageCondition.INTACT, "RACK-2"));

        // Attempt to create ParcelPhoto for Parcel 1 referencing Intake of Parcel 2!
        // fk_photos_intake_parcel_society FOREIGN KEY (intake_id, parcel_id, society_id) REFERENCES parcel_intakes (id, parcel_id, society_id)
        // Must be rejected by MySQL because (intakeForParcel2.id, parcel1.id, society.id) does NOT exist in parcel_intakes!
        ParcelPhoto mismatchedPhoto = new ParcelPhoto(society, parcel1, intakeForParcel2, PhotoType.INTAKE_CONDITION,
                "path/test.jpg", "test.jpg", 1000L, "image/jpeg", "dummychecksum");

        assertThatThrownBy(() -> {
            photoRepository.saveAndFlush(mismatchedPhoto);
        }).isInstanceOf(DataIntegrityViolationException.class);
    }
}

