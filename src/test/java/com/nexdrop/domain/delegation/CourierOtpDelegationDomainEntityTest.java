package com.nexdrop.domain.delegation;

import com.nexdrop.domain.delegation.model.CourierOtpDelegation;
import com.nexdrop.domain.delegation.model.CourierOtpStatus;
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
import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
@ActiveProfiles("test")
class CourierOtpDelegationDomainEntityTest {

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
    private EntityManager entityManager;

    private Society society;
    private Building building;
    private ApartmentUnit unit;
    private User resident;
    private User staff;
    private Parcel parcel;

    @BeforeEach
    void setUp() {
        society = societyRepository.save(new Society("Willow Creek", "WC-01", "44 Willow Way", "Bangalore"));
        building = buildingRepository.save(new Building(society, "Block A", 8));
        unit = unitRepository.save(new ApartmentUnit(society, building, "201", 2));
        resident = userRepository.save(new User(society, unit, "+919800011122", "resident@wc.com",
                "$2a$10$hashResident1", "Deepak Verma", UserRole.RESIDENT));
        staff = userRepository.save(new User(society, null, "+919800011133", "staff@wc.com",
                "$2a$10$hashStaff1", "Sunil Gate", UserRole.RECEPTION));
        parcel = parcelRepository.save(new Parcel(society, unit, resident, "TRACK-DEL-1", "Amazon"));
    }

    @Test
    @DisplayName("Should persist and retrieve CourierOtpDelegation with encrypted fields and timestamps")
    void shouldPersistAndRetrieveCourierOtpDelegation() {
        CourierOtpDelegation delegation = new CourierOtpDelegation(
                society, parcel, "base64Ciphertext==", "base64Iv==", "base64AuthTag==", 1
        );

        CourierOtpDelegation saved = delegationRepository.save(delegation);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.getStatus()).isEqualTo(CourierOtpStatus.PENDING);
        assertThat(saved.getActiveParcelId()).isEqualTo(parcel.getId());
        assertThat(saved.getKeyVersion()).isEqualTo(1);
        assertThat(saved.getEncryptedOtp()).isEqualTo("base64Ciphertext==");
        assertThat(saved.getInitializationVector()).isEqualTo("base64Iv==");
        assertThat(saved.getAuthTag()).isEqualTo("base64AuthTag==");

        Optional<CourierOtpDelegation> found = delegationRepository.findByIdAndSocietyId(saved.getId(), society.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getParcel().getId()).isEqualTo(parcel.getId());

        Optional<CourierOtpDelegation> active = delegationRepository
                .findBySocietyIdAndParcelIdAndActiveParcelIdNotNull(society.getId(), parcel.getId());
        assertThat(active).isPresent();
        assertThat(active.get().getId()).isEqualTo(saved.getId());

        // toString security check: MUST NOT contain encryptedOtp value
        String str = saved.toString();
        assertThat(str).doesNotContain("base64Ciphertext==");
        assertThat(str).contains("CourierOtpDelegation");
    }

    @Test
    @DisplayName("Should update delegation status and clear active_parcel_id on deactivation")
    void shouldUpdateStatusAndClearActiveParcelId() {
        CourierOtpDelegation delegation = delegationRepository.save(new CourierOtpDelegation(
                society, parcel, "cipher1==", "iv1==", "tag1==", 1
        ));

        assertThat(delegation.getActiveParcelId()).isEqualTo(parcel.getId());

        delegation.setFirstAccessedAt(LocalDateTime.now());
        delegation.setFirstAccessedByStaff(staff);
        delegation.setRecoveryExpiresAt(LocalDateTime.now().plusSeconds(60));
        delegation.deactivate(CourierOtpStatus.ACCESSED);

        CourierOtpDelegation updated = delegationRepository.saveAndFlush(delegation);

        assertThat(updated.getActiveParcelId()).isNull();
        assertThat(updated.getStatus()).isEqualTo(CourierOtpStatus.ACCESSED);
        assertThat(updated.getFirstAccessedByStaff()).isNotNull();
        assertThat(updated.getFirstAccessedByStaff().getId()).isEqualTo(staff.getId());

        Optional<CourierOtpDelegation> active = delegationRepository
                .findBySocietyIdAndParcelIdAndActiveParcelIdNotNull(society.getId(), parcel.getId());
        assertThat(active).isEmpty();
    }

    @Test
    @DisplayName("Should persist and retrieve immutable OtpAccessLog audit trail (C3)")
    void shouldPersistAndRetrieveOtpAccessLog() {
        CourierOtpDelegation delegation = delegationRepository.save(new CourierOtpDelegation(
                society, parcel, "cipher2==", "iv2==", "tag2==", 1
        ));

        String idempotencyHash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
        OtpAccessLog log = new OtpAccessLog(
                society, delegation, parcel, staff, idempotencyHash,
                OtpAccessOutcome.INITIAL_SUCCESS, "POS-TERMINAL-01"
        );

        OtpAccessLog saved = accessLogRepository.save(log);
        entityManager.flush();

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getAccessedAt()).isNotNull();
        assertThat(saved.getAccessOutcome()).isEqualTo(OtpAccessOutcome.INITIAL_SUCCESS);
        assertThat(saved.getIdempotencyKeyHash()).isEqualTo(idempotencyHash);
        assertThat(saved.getTerminalDeviceId()).isEqualTo("POS-TERMINAL-01");

        Optional<OtpAccessLog> found = accessLogRepository.findById(saved.getId());
        assertThat(found).isPresent();

        List<OtpAccessLog> byDelegation = accessLogRepository
                .findBySocietyIdAndDelegationIdOrderByAccessedAtDesc(society.getId(), delegation.getId());
        assertThat(byDelegation).hasSize(1);

        Optional<OtpAccessLog> idempotentMatch = accessLogRepository
                .findBySocietyIdAndDelegationIdAndIdempotencyKeyHashAndStaffId(
                        society.getId(), delegation.getId(), idempotencyHash, staff.getId());
        assertThat(idempotentMatch).isPresent();

        // toString check
        String logStr = saved.toString();
        assertThat(logStr).contains("INITIAL_SUCCESS");
        assertThat(logStr).contains(idempotencyHash);
    }

    @Test
    @DisplayName("Should verify entity equality, hashCode and Hibernate proxy compatibility for CourierOtpDelegation and OtpAccessLog")
    void shouldVerifyEqualityHashCodeAndProxyCompatibility() {
        CourierOtpDelegation delegation = delegationRepository.saveAndFlush(new CourierOtpDelegation(
                society, parcel, "cipher3==", "iv3==", "tag3==", 1
        ));

        OtpAccessLog log = accessLogRepository.save(new OtpAccessLog(
                society, delegation, parcel, staff, "hash123", OtpAccessOutcome.INITIAL_SUCCESS, "TERM-1"
        ));
        entityManager.flush();

        Long delegationId = delegation.getId();
        Long logId = log.getId();

        entityManager.clear();

        CourierOtpDelegation delegationProxy = entityManager.getReference(CourierOtpDelegation.class, delegationId);
        OtpAccessLog logProxy = entityManager.getReference(OtpAccessLog.class, logId);

        assertThat(Hibernate.isInitialized(delegationProxy)).isFalse();
        assertThat(Hibernate.isInitialized(logProxy)).isFalse();

        assertThat(delegationProxy.hashCode()).isEqualTo(CourierOtpDelegation.class.hashCode());
        assertThat(logProxy.hashCode()).isEqualTo(OtpAccessLog.class.hashCode());

        CourierOtpDelegation loadedDelegation = delegationRepository.findById(delegationId).orElseThrow();
        OtpAccessLog loadedLog = accessLogRepository.findById(logId).orElseThrow();

        assertThat(delegationProxy).isEqualTo(loadedDelegation);
        assertThat(loadedDelegation).isEqualTo(delegationProxy);
        assertThat(logProxy).isEqualTo(loadedLog);
        assertThat(loadedLog).isEqualTo(logProxy);

        Set<CourierOtpDelegation> set = new HashSet<>();
        set.add(delegationProxy);
        assertThat(set).contains(loadedDelegation);
        assertThat(set.add(loadedDelegation)).isFalse();
    }
}

