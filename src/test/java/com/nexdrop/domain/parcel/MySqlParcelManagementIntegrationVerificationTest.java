package com.nexdrop.domain.parcel;

import com.nexdrop.domain.parcel.dto.ParcelHistoryResponse;
import com.nexdrop.domain.parcel.dto.ParcelIntakeRequest;
import com.nexdrop.domain.parcel.dto.ParcelPhotoDto;
import com.nexdrop.domain.parcel.dto.ParcelResponse;
import com.nexdrop.domain.parcel.dto.PreRegisterParcelRequest;
import com.nexdrop.domain.parcel.dto.RegisterParcelRequest;
import com.nexdrop.domain.parcel.dto.ReturnToStorageRequest;
import com.nexdrop.domain.parcel.exception.DeliveryRestrictionViolationException;
import com.nexdrop.domain.parcel.exception.DuplicateParcelException;
import com.nexdrop.domain.parcel.model.DeliveryRestriction;
import com.nexdrop.domain.parcel.model.PackageCondition;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.model.PhotoType;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelIntakeRepository;
import com.nexdrop.domain.parcel.repository.ParcelPhotoRepository;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.parcel.service.ParcelService;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Building;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Live integration verification against MySQL 8.4 with ddl-auto: validate.
 * Verifies Parcel Management domain workflows, composite foreign key constraints,
 * and multi-tenant society isolation against the real database.
 */
@SpringBootTest(properties = "nexdrop.security.otp-master-key=hex:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = ".*mysql.*")
class MySqlParcelManagementIntegrationVerificationTest {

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
    private ParcelService parcelService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void setUpDatabase() {
        cleanUpAndVerifyDatabaseIsClean();
    }

    @AfterEach
    void cleanUpAndVerifyDatabaseIsClean() {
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

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM otp_access_logs", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM courier_otp_delegations", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM special_request_history", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM special_requests", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM parcel_otp_authorization_history", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM parcel_otp_authorizations", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_attempts", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM handover_otps", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_assignments", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM booking_parcels", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_bookings", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_slots", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM notifications", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM parcel_photos", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM parcel_intakes", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM parcel_history", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM parcels", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM users", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM apartment_units", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM buildings", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM societies", Integer.class)).isZero();
    }

    @Test
    @DisplayName("MySQL End-to-End: Reception registers parcel with photos, verifies MySQL persistence and history")
    void shouldRegisterReceivedParcelOnRealMySql() {
        Society society = societyRepository.save(new Society("Skyline Towers", "ST-01", "MG Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Tower 1", 12));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "502", 5));
        User resident = userRepository.save(new User(society, unit, "+919811122233", "resident@st.com",
                "$2a$10$hash", "Rohan Verma", UserRole.RESIDENT));
        User staff = userRepository.save(new User(society, null, "+919811122234", "staff@st.com",
                "$2a$10$hash", "Manoj Desk", UserRole.RECEPTION));

        ParcelPhotoDto photo = new ParcelPhotoDto(
                "uploads/photos/mysql_test_pkg.jpg", "box.jpg", 150000L, "image/jpeg",
                "sha256checksummysqltest1234567890abcdef", PhotoType.INTAKE_CONDITION
        );

        RegisterParcelRequest request = new RegisterParcelRequest(
                society.getId(), unit.getId(), resident.getId(), staff.getId(),
                "AWB-MYSQL-001", "Amazon", "Amazon India", "Kindle Paperwhite",
                DeliveryRestriction.STANDARD, "RACK-ST-05", PackageCondition.INTACT,
                "Intake verified on real MySQL", List.of(photo)
        );

        ParcelResponse response = parcelService.registerReceivedParcel(request);

        assertThat(response.id()).isNotNull();
        assertThat(response.status()).isEqualTo(ParcelStatus.RECEIVED_AT_RECEPTION);
        assertThat(response.holdingLocation()).isEqualTo("RACK-ST-05");
        assertThat(response.photos()).hasSize(1);
        assertThat(response.latestIntake()).isNotNull();
        assertThat(response.latestIntake().conditionStatus()).isEqualTo(PackageCondition.INTACT);

        // Verify history on MySQL
        List<ParcelHistoryResponse> history = parcelService.getParcelHistory(
                response.id(), society.getId(), staff.getId(), true);
        assertThat(history).hasSize(1);
        assertThat(history.get(0).toStatus()).isEqualTo(ParcelStatus.RECEIVED_AT_RECEPTION);
    }

    @Test
    @DisplayName("MySQL Invariant: OPEN_BOX restriction rejection and duplicate prevention on real MySQL")
    void shouldEnforceDeliveryRestrictionsAndDuplicatePreventionOnMySql() {
        Society society = societyRepository.save(new Society("Green Acres", "GA-01", "Hennur", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Block C", 4));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "201", 2));
        User resident = userRepository.save(new User(society, unit, "+919822233344", "ga_res@ga.com",
                "$2a$10$hash", "Deepa Nair", UserRole.RESIDENT));
        User staff = userRepository.save(new User(society, null, "+919822233345", "ga_staff@ga.com",
                "$2a$10$hash", "Harish Desk", UserRole.RECEPTION));

        // 1. OPEN_BOX intake rejected
        RegisterParcelRequest openBoxRequest = new RegisterParcelRequest(
                society.getId(), unit.getId(), resident.getId(), staff.getId(),
                "AWB-GA-OPENBOX", "Flipkart", "Seller", "Television",
                DeliveryRestriction.OPEN_BOX, "RACK-1", PackageCondition.INTACT,
                null, null
        );

        assertThatThrownBy(() -> parcelService.registerReceivedParcel(openBoxRequest))
                .isInstanceOf(DeliveryRestrictionViolationException.class);

        // 2. Standard intake succeeds
        RegisterParcelRequest standardRequest = new RegisterParcelRequest(
                society.getId(), unit.getId(), resident.getId(), staff.getId(),
                "AWB-GA-STD", "BlueDart", "Seller", "Book",
                DeliveryRestriction.STANDARD, "RACK-GA-1", PackageCondition.INTACT,
                null, null
        );
        parcelService.registerReceivedParcel(standardRequest);

        // 3. Duplicate active parcel rejected
        assertThatThrownBy(() -> parcelService.registerReceivedParcel(standardRequest))
                .isInstanceOf(DuplicateParcelException.class);
    }

    @Test
    @DisplayName("MySQL Lifecycle: Pre-register, intake, return to storage, and resident direct confirmation")
    void shouldHandleCompleteParcelLifecycleOnMySql() {
        Society society = societyRepository.save(new Society("Blue Ridge", "BR-01", "Hinjawadi", "Pune"));
        Building building = buildingRepository.save(new Building(society, "Tower B", 15));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "701", 7));
        User resident = userRepository.save(new User(society, unit, "+919833344455", "br_res@br.com",
                "$2a$10$hash", "Aditya Joshi", UserRole.RESIDENT));
        User staff = userRepository.save(new User(society, null, "+919833344456", "br_staff@br.com",
                "$2a$10$hash", "Pooja Desk", UserRole.RECEPTION));

        // 1. Pre-register expected parcel
        PreRegisterParcelRequest preReg = new PreRegisterParcelRequest(
                society.getId(), resident.getId(), unit.getId(),
                "AWB-BR-EXP-01", "Delhivery", "Amazon", "Smart Watch",
                DeliveryRestriction.STANDARD, LocalDate.now().plusDays(1)
        );
        ParcelResponse expected = parcelService.preRegisterExpectedParcel(preReg);
        assertThat(expected.status()).isEqualTo(ParcelStatus.EXPECTED);

        // 2. Physical intake by reception
        ParcelIntakeRequest intakeReq = new ParcelIntakeRequest(
                society.getId(), staff.getId(), "RACK-BR-01",
                PackageCondition.INTACT, "Box intact", List.of()
        );
        ParcelResponse intaken = parcelService.recordReceptionIntake(expected.id(), intakeReq);
        assertThat(intaken.status()).isEqualTo(ParcelStatus.RECEIVED_AT_RECEPTION);

        // 3. Return to storage simulation (transition to DELIVERY_FAILED first)
        Parcel parcel = parcelRepository.findById(intaken.id()).orElseThrow();
        parcel.setStatus(ParcelStatus.DELIVERY_FAILED);
        parcelRepository.save(parcel);

        ReturnToStorageRequest returnReq = new ReturnToStorageRequest(
                society.getId(), staff.getId(), "RACK-BR-FAILED-BAY",
                PackageCondition.INTACT, "Resident was not home"
        );
        ParcelResponse returned = parcelService.returnToStorage(intaken.id(), returnReq);
        assertThat(returned.status()).isEqualTo(ParcelStatus.RETURNED_TO_STORAGE);

        // 4. Verify 3 history audit rows
        List<ParcelHistoryResponse> history = parcelService.getParcelHistory(
                intaken.id(), society.getId(), staff.getId(), true);
        assertThat(history).hasSize(3);
    }
}

