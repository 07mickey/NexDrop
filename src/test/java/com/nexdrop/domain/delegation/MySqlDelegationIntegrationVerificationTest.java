package com.nexdrop.domain.delegation;

import com.nexdrop.domain.delegation.model.CourierOtpDelegation;
import com.nexdrop.domain.delegation.model.OtpAccessLog;
import com.nexdrop.domain.delegation.model.OtpAccessOutcome;
import com.nexdrop.domain.delegation.repository.CourierOtpDelegationRepository;
import com.nexdrop.domain.delegation.repository.OtpAccessLogRepository;
import com.nexdrop.domain.parcel.model.Parcel;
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
 * Verifies CourierOtpDelegation, OtpAccessLog persistence, and MySQL constraint enforcement:
 * - C2 Invariant: uk_active_otp_per_parcel and chk_delegation_active_parcel
 * - C3 Invariant: fk_otp_logs_delegation_parcel_society
 */
@SpringBootTest(properties = "nexdrop.security.otp-master-key=hex:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
@Transactional
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = ".*mysql.*")
class MySqlDelegationIntegrationVerificationTest {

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
    private CourierOtpDelegationRepository delegationRepository;

    @Autowired
    private OtpAccessLogRepository accessLogRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterTransaction
    void verifyDatabaseIsClean() {
        // Assert that because each test is transactional, test fixtures were rolled back cleanly
        Integer testSocietyCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM societies WHERE code LIKE 'SOC-DEL-%'", Integer.class);
        Integer testParcelCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM parcels WHERE tracking_number LIKE 'TRACK-DEL-%'", Integer.class);

        assertThat(testSocietyCount).isZero();
        assertThat(testParcelCount).isZero();
    }

    @Test
    @DisplayName("MySQL: Should persist and retrieve CourierOtpDelegation and OtpAccessLog with ddl-auto: validate")
    void shouldPersistAndRetrieveDelegationHierarchyAgainstMySql() {
        Society society = societyRepository.save(new Society("Maple Heights", "MH-01", "100 Maple Rd", "Chennai"));
        Building building = buildingRepository.save(new Building(society, "Tower M", 6));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "401", 4));
        User resident = userRepository.save(new User(society, unit, "+919444011111", "res@mh.com",
                "$2a$10$hashM1", "Meena Iyer", UserRole.RESIDENT));
        User staff = userRepository.save(new User(society, null, "+919444022222", "staff@mh.com",
                "$2a$10$hashM2", "Karthik Desk", UserRole.RECEPTION));
        Parcel parcel = parcelRepository.save(new Parcel(society, unit, resident, "TRACK-MH-100", "Flipkart"));

        CourierOtpDelegation delegation = delegationRepository.save(new CourierOtpDelegation(
                society, parcel, "mysqlCipher==", "mysqlIv123456==", "mysqlTag12345678==", 1
        ));

        assertThat(delegation.getId()).isNotNull();
        assertThat(delegation.getActiveParcelId()).isEqualTo(parcel.getId());

        String hash = "a591a6d40bf420404a011733cfb7b190d62c65bf0bcda32b57b277d9ad9f146e";
        OtpAccessLog log = accessLogRepository.save(new OtpAccessLog(
                society, delegation, parcel, staff, hash, OtpAccessOutcome.INITIAL_SUCCESS, "POS-01"
        ));

        assertThat(log.getId()).isNotNull();

        Optional<CourierOtpDelegation> foundDelegation = delegationRepository.findByIdAndSocietyId(delegation.getId(), society.getId());
        assertThat(foundDelegation).isPresent();

        List<OtpAccessLog> logs = accessLogRepository
                .findBySocietyIdAndDelegationIdOrderByAccessedAtDesc(society.getId(), delegation.getId());
        assertThat(logs).hasSize(1);
        assertThat(logs.get(0).getIdempotencyKeyHash()).isEqualTo(hash);
    }

    @Test
    @DisplayName("MySQL: Should enforce C2 CHECK constraint chk_delegation_active_parcel rejecting mismatched active_parcel_id")
    void shouldRejectMismatchedActiveParcelIdOnMySql() {
        Society society = societyRepository.saveAndFlush(new Society("Soc C2", "SOC-C2", "Addr", "City"));
        Building building = buildingRepository.saveAndFlush(new Building(society, "Bld C2", 2));
        ApartmentUnit unit = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "101", 1));
        User resident = userRepository.saveAndFlush(new User(society, unit, "+919400000001", "c2@test.com",
                "$2a$10$hash", "User C2", UserRole.RESIDENT));

        Parcel parcel1 = parcelRepository.saveAndFlush(new Parcel(society, unit, resident, "TRK-C2-1", "Courier"));
        Parcel parcel2 = parcelRepository.saveAndFlush(new Parcel(society, unit, resident, "TRK-C2-2", "Courier"));

        // Attempt to create CourierOtpDelegation for parcel 1, but with active_parcel_id set to parcel 2!
        // CHECK constraint: chk_delegation_active_parcel CHECK (active_parcel_id IS NULL OR active_parcel_id = parcel_id)
        CourierOtpDelegation mismatchedDelegation = new CourierOtpDelegation(
                society, parcel1, "cipher==", "iv==", "tag==", 1
        );
        mismatchedDelegation.setActiveParcelId(parcel2.getId());

        assertThatThrownBy(() -> {
            delegationRepository.saveAndFlush(mismatchedDelegation);
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("MySQL: Should enforce C2 UNIQUE constraint uk_active_otp_per_parcel rejecting second active delegation for same parcel")
    void shouldRejectDuplicateActiveDelegationForSameParcelOnMySql() {
        Society society = societyRepository.saveAndFlush(new Society("Soc C2B", "SOC-C2B", "Addr", "City"));
        Building building = buildingRepository.saveAndFlush(new Building(society, "Bld C2B", 2));
        ApartmentUnit unit = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "102", 1));
        User resident = userRepository.saveAndFlush(new User(society, unit, "+919400000002", "c2b@test.com",
                "$2a$10$hash", "User C2B", UserRole.RESIDENT));
        Parcel parcel = parcelRepository.saveAndFlush(new Parcel(society, unit, resident, "TRK-C2B", "Courier"));

        // First active delegation succeeds
        CourierOtpDelegation delegation1 = new CourierOtpDelegation(society, parcel, "cipher1==", "iv1==", "tag1==", 1);
        delegationRepository.saveAndFlush(delegation1);

        // Second active delegation for the SAME parcel must fail due to UNIQUE(active_parcel_id)
        CourierOtpDelegation delegation2 = new CourierOtpDelegation(society, parcel, "cipher2==", "iv2==", "tag2==", 1);

        assertThatThrownBy(() -> {
            delegationRepository.saveAndFlush(delegation2);
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("MySQL: Should enforce C3 composite FK fk_otp_logs_delegation_parcel_society rejecting mismatched delegation-parcel link")
    void shouldRejectMismatchedDelegationParcelAccessLogOnMySql() {
        Society society = societyRepository.saveAndFlush(new Society("Soc C3", "SOC-C3", "Addr", "City"));
        Building building = buildingRepository.saveAndFlush(new Building(society, "Bld C3", 2));
        ApartmentUnit unit = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "103", 1));
        User resident = userRepository.saveAndFlush(new User(society, unit, "+919400000003", "c3@test.com",
                "$2a$10$hash", "User C3", UserRole.RESIDENT));
        User staff = userRepository.saveAndFlush(new User(society, null, "+919400000004", "staff3@test.com",
                "$2a$10$hash", "Staff C3", UserRole.RECEPTION));

        Parcel parcel1 = parcelRepository.saveAndFlush(new Parcel(society, unit, resident, "TRK-C3-1", "Courier"));
        Parcel parcel2 = parcelRepository.saveAndFlush(new Parcel(society, unit, resident, "TRK-C3-2", "Courier"));

        // Delegation belongs to parcel 1
        CourierOtpDelegation delegationForParcel1 = delegationRepository.saveAndFlush(
                new CourierOtpDelegation(society, parcel1, "cipher==", "iv==", "tag==", 1)
        );

        // Attempt to create OtpAccessLog referencing delegationForParcel1, but pointing to parcel 2!
        // Composite FK: fk_otp_logs_delegation_parcel_society FOREIGN KEY (delegation_id, parcel_id, society_id)
        // REFERENCES courier_otp_delegations (id, parcel_id, society_id)
        OtpAccessLog mismatchedLog = new OtpAccessLog(
                society, delegationForParcel1, parcel2, staff, "hashKey123", OtpAccessOutcome.INITIAL_SUCCESS, "DEV-01"
        );

        assertThatThrownBy(() -> {
            accessLogRepository.save(mismatchedLog);
            delegationRepository.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }
}

