package com.nexdrop.domain.parcel;

import com.nexdrop.domain.parcel.model.DeliveryRestriction;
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
import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
@ActiveProfiles("test")
class ParcelDomainEntityTest {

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
    private EntityManager entityManager;

    private Society society;
    private Building building;
    private ApartmentUnit unit;
    private User resident;
    private User staff;

    @BeforeEach
    void setUp() {
        society = societyRepository.save(new Society("Green Valley", "GV-01", "12 Maple St", "Pune"));
        building = buildingRepository.save(new Building(society, "Tower 1", 10));
        unit = unitRepository.save(new ApartmentUnit(society, building, "101", 1));
        resident = userRepository.save(new User(society, unit, "+919876543210", "resident@gv.com",
                "$2a$10$hashResident123", "Amit Kumar", UserRole.RESIDENT));
        staff = userRepository.save(new User(society, null, "+919876543211", "staff@gv.com",
                "$2a$10$hashStaff123", "Rajesh Desk", UserRole.RECEPTION));
    }

    @Test
    @DisplayName("Should persist and retrieve Parcel with distinct restriction and status enums")
    void shouldPersistAndRetrieveParcel() {
        Parcel parcel = new Parcel(society, unit, resident, "AWB-100200", "BlueDart");
        parcel.setVendorName("Amazon");
        parcel.setItemDescription("Electronics - Wireless Earbuds");
        parcel.setDeliveryRestriction(DeliveryRestriction.STANDARD);
        parcel.setStatus(ParcelStatus.EXPECTED);
        parcel.setExpectedDate(LocalDate.now().plusDays(2));

        Parcel saved = parcelRepository.save(parcel);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.getDeliveryRestriction()).isEqualTo(DeliveryRestriction.STANDARD);
        assertThat(saved.getStatus()).isEqualTo(ParcelStatus.EXPECTED);

        Optional<Parcel> found = parcelRepository.findByIdAndSocietyId(saved.getId(), society.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getTrackingNumber()).isEqualTo("AWB-100200");

        List<Parcel> byResident = parcelRepository.findBySocietyIdAndResidentId(society.getId(), resident.getId());
        assertThat(byResident).hasSize(1);

        List<Parcel> byUnit = parcelRepository.findBySocietyIdAndUnitId(society.getId(), unit.getId());
        assertThat(byUnit).hasSize(1);

        List<Parcel> byCourierTracking = parcelRepository
                .findBySocietyIdAndCourierPartnerAndTrackingNumber(society.getId(), "BlueDart", "AWB-100200");
        assertThat(byCourierTracking).hasSize(1);

        List<Parcel> byTracking = parcelRepository
                .findBySocietyIdAndTrackingNumber(society.getId(), "AWB-100200");
        assertThat(byTracking).hasSize(1);
        assertThat(byTracking.get(0).getId()).isEqualTo(saved.getId());

        // toString security check
        String str = saved.toString();
        assertThat(str).contains("AWB-100200");
        assertThat(str).contains("BlueDart");
    }

    @Test
    @DisplayName("Should persist and retrieve ParcelIntake tied to Parcel and Staff")
    void shouldPersistAndRetrieveParcelIntake() {
        Parcel parcel = parcelRepository.save(new Parcel(society, unit, resident, "AWB-INTAKE-1", "Delhivery"));

        ParcelIntake intake = new ParcelIntake(society, parcel, staff, IntakeType.INITIAL_RECEIPT,
                PackageCondition.INTACT, "RACK-A1");
        intake.setStaffNotes("Box in perfect shape");

        ParcelIntake saved = intakeRepository.save(intake);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getIntakeTimestamp()).isNotNull();
        assertThat(saved.getIntakeType()).isEqualTo(IntakeType.INITIAL_RECEIPT);
        assertThat(saved.getConditionStatus()).isEqualTo(PackageCondition.INTACT);
        assertThat(saved.getHoldingRack()).isEqualTo("RACK-A1");
        assertThat(saved.getStaffNotes()).isEqualTo("Box in perfect shape");

        Optional<ParcelIntake> found = intakeRepository.findByIdAndSocietyId(saved.getId(), society.getId());
        assertThat(found).isPresent();

        List<ParcelIntake> byParcel = intakeRepository.findBySocietyIdAndParcelId(society.getId(), parcel.getId());
        assertThat(byParcel).hasSize(1);

        List<ParcelIntake> byStaff = intakeRepository.findBySocietyIdAndStaffId(society.getId(), staff.getId());
        assertThat(byStaff).hasSize(1);
    }

    @Test
    @DisplayName("Should persist ParcelPhoto with nullable intake relationship")
    void shouldPersistParcelPhotoWithAndWithoutIntake() {
        Parcel parcel = parcelRepository.save(new Parcel(society, unit, resident, "AWB-PHOTO-1", "DTDC"));
        ParcelIntake intake = intakeRepository.save(new ParcelIntake(society, parcel, staff,
                IntakeType.INITIAL_RECEIPT, PackageCondition.TORN, "RACK-TORN-1"));

        // 1. Photo with non-null intake (intake damage proof)
        ParcelPhoto intakePhoto = new ParcelPhoto(society, parcel, intake, PhotoType.DAMAGE_PROOF,
                "uploads/parcel-photos/torn1.jpg", "torn_box.jpg", 1024500L, "image/jpeg",
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");

        ParcelPhoto savedIntakePhoto = photoRepository.save(intakePhoto);
        assertThat(savedIntakePhoto.getId()).isNotNull();
        assertThat(savedIntakePhoto.getIntake()).isNotNull();
        assertThat(savedIntakePhoto.getPhotoType()).isEqualTo(PhotoType.DAMAGE_PROOF);
        assertThat(savedIntakePhoto.getCreatedAt()).isNotNull();

        // 2. Photo with NULL intake (direct delivery handover proof)
        ParcelPhoto directDeliveryPhoto = new ParcelPhoto(society, parcel, null, PhotoType.HANDOVER_PROOF,
                "uploads/parcel-photos/handover1.jpg", "direct_handover.jpg", 850200L, "image/jpeg",
                "2c26b46b68ffc68ff99b453c1d30413413422d706483bfa0f98a5e886266e7ae");

        ParcelPhoto savedDirectPhoto = photoRepository.save(directDeliveryPhoto);
        assertThat(savedDirectPhoto.getId()).isNotNull();
        assertThat(savedDirectPhoto.getIntake()).isNull();
        assertThat(savedDirectPhoto.getPhotoType()).isEqualTo(PhotoType.HANDOVER_PROOF);

        List<ParcelPhoto> parcelPhotos = photoRepository.findBySocietyIdAndParcelId(society.getId(), parcel.getId());
        assertThat(parcelPhotos).hasSize(2);

        List<ParcelPhoto> intakePhotos = photoRepository.findBySocietyIdAndIntakeId(society.getId(), intake.getId());
        assertThat(intakePhotos).hasSize(1);
        assertThat(intakePhotos.get(0).getId()).isEqualTo(savedIntakePhoto.getId());
    }

    @Test
    @DisplayName("Should persist and retrieve immutable append-only ParcelHistory audit trail")
    void shouldPersistAndRetrieveParcelHistory() {
        Parcel parcel = parcelRepository.save(new Parcel(society, unit, resident, "AWB-HIST-1", "Ekart"));

        ParcelHistory event1 = new ParcelHistory(society, parcel, null, ParcelStatus.EXPECTED,
                resident, UserRole.RESIDENT, "Resident pre-registered expected parcel");
        ParcelHistory event2 = new ParcelHistory(society, parcel, ParcelStatus.EXPECTED, ParcelStatus.RECEIVED_AT_RECEPTION,
                staff, UserRole.RECEPTION, "Physical reception intake completed at front desk");

        historyRepository.save(event1);
        historyRepository.save(event2);

        List<ParcelHistory> history = historyRepository
                .findBySocietyIdAndParcelIdOrderByCreatedAtAsc(society.getId(), parcel.getId());
        assertThat(history).hasSize(2);
        assertThat(history.get(0).getFromStatus()).isNull();
        assertThat(history.get(0).getToStatus()).isEqualTo(ParcelStatus.EXPECTED);
        assertThat(history.get(1).getFromStatus()).isEqualTo(ParcelStatus.EXPECTED);
        assertThat(history.get(1).getToStatus()).isEqualTo(ParcelStatus.RECEIVED_AT_RECEPTION);
        assertThat(history.get(1).getActor().getId()).isEqualTo(staff.getId());
        assertThat(history.get(1).getActorRole()).isEqualTo(UserRole.RECEPTION);
    }

    @Test
    @DisplayName("Should verify entity equality, hashCode and Hibernate proxy compatibility for Parcel")
    void shouldVerifyParcelEqualityHashCodeAndProxyCompatibility() {
        Parcel transient1 = new Parcel(society, unit, resident, "TR-1", "Partner");
        Parcel transient2 = new Parcel(society, unit, resident, "TR-2", "Partner");

        assertThat(transient1).isNotEqualTo(transient2);
        assertThat(transient1).isEqualTo(transient1);
        assertThat(transient1.hashCode()).isEqualTo(Parcel.class.hashCode());

        Set<Parcel> set = new HashSet<>();
        set.add(transient1);
        assertThat(set).contains(transient1);

        Parcel persisted = parcelRepository.saveAndFlush(transient1);
        assertThat(persisted.hashCode()).isEqualTo(Parcel.class.hashCode());
        assertThat(set).contains(persisted);

        Long parcelId = persisted.getId();
        entityManager.clear();

        Parcel proxy = entityManager.getReference(Parcel.class, parcelId);
        assertThat(Hibernate.isInitialized(proxy)).isFalse();
        assertThat(proxy.hashCode()).isEqualTo(Parcel.class.hashCode());

        Parcel loaded = parcelRepository.findById(parcelId).orElseThrow();
        assertThat(proxy).isEqualTo(loaded);
        assertThat(loaded).isEqualTo(proxy);

        Set<Parcel> proxySet = new HashSet<>();
        proxySet.add(proxy);
        assertThat(proxySet).contains(loaded);
        assertThat(proxySet.add(loaded)).isFalse();
        assertThat(proxySet).hasSize(1);
    }

    @Test
    @DisplayName("Should verify entity equality, hashCode and Hibernate proxy compatibility for ParcelIntake, ParcelPhoto, ParcelHistory")
    void shouldVerifyChildEntitiesEqualityHashCodeAndProxyCompatibility() {
        Parcel parcel = parcelRepository.saveAndFlush(new Parcel(society, unit, resident, "AWB-CHILD-1", "Courier"));
        ParcelIntake intake = intakeRepository.saveAndFlush(new ParcelIntake(society, parcel, staff,
                IntakeType.INITIAL_RECEIPT, PackageCondition.INTACT, "RACK-1"));
        ParcelPhoto photo = photoRepository.saveAndFlush(new ParcelPhoto(society, parcel, intake, PhotoType.INTAKE_CONDITION,
                "path/to/img", "img.jpg", 100L, "image/jpeg", "checksum"));
        ParcelHistory history = historyRepository.save(new ParcelHistory(society, parcel, null,
                ParcelStatus.EXPECTED, resident, UserRole.RESIDENT, "Created"));
        entityManager.flush();

        Long intakeId = intake.getId();
        Long photoId = photo.getId();
        Long historyId = history.getId();

        entityManager.clear();

        ParcelIntake intakeProxy = entityManager.getReference(ParcelIntake.class, intakeId);
        ParcelPhoto photoProxy = entityManager.getReference(ParcelPhoto.class, photoId);
        ParcelHistory historyProxy = entityManager.getReference(ParcelHistory.class, historyId);

        assertThat(Hibernate.isInitialized(intakeProxy)).isFalse();
        assertThat(Hibernate.isInitialized(photoProxy)).isFalse();
        assertThat(Hibernate.isInitialized(historyProxy)).isFalse();

        assertThat(intakeProxy.hashCode()).isEqualTo(ParcelIntake.class.hashCode());
        assertThat(photoProxy.hashCode()).isEqualTo(ParcelPhoto.class.hashCode());
        assertThat(historyProxy.hashCode()).isEqualTo(ParcelHistory.class.hashCode());

        assertThat(intakeProxy).isEqualTo(intakeRepository.findById(intakeId).orElseThrow());
        assertThat(photoProxy).isEqualTo(photoRepository.findById(photoId).orElseThrow());
        assertThat(historyProxy).isEqualTo(historyRepository.findById(historyId).orElseThrow());
    }

    @Test
    @DisplayName("Should retrieve multiple parcels sharing identical tracking number across different couriers in same society")
    void shouldRetrieveMultipleParcelsSharingIdenticalTrackingNumberAcrossDifferentCouriers() {
        ApartmentUnit unit2 = unitRepository.save(new ApartmentUnit(society, building, "102", 1));
        User resident2 = userRepository.save(new User(society, unit2, "+919876543212", "resident2@gv.com",
                "$2a$10$hashResident123", "Priya Sharma", UserRole.RESIDENT));

        String sharedTrackingNumber = "AWB-SHARED-99999";

        Parcel parcel1 = new Parcel(society, unit, resident, sharedTrackingNumber, "BlueDart");
        Parcel parcel2 = new Parcel(society, unit2, resident2, sharedTrackingNumber, "DTDC");

        Parcel saved1 = parcelRepository.save(parcel1);
        Parcel saved2 = parcelRepository.save(parcel2);

        assertThat(saved1.getId()).isNotNull();
        assertThat(saved2.getId()).isNotNull();
        assertThat(saved1.getId()).isNotEqualTo(saved2.getId());

        entityManager.flush();
        entityManager.clear();

        List<Parcel> results = parcelRepository.findBySocietyIdAndTrackingNumber(society.getId(), sharedTrackingNumber);

        assertThat(results).hasSize(2);
        assertThat(results).extracting(Parcel::getId).containsExactlyInAnyOrder(saved1.getId(), saved2.getId());
        assertThat(results).extracting(Parcel::getCourierPartner).containsExactlyInAnyOrder("BlueDart", "DTDC");
        assertThat(results.get(0).getCourierPartner()).isNotEqualTo(results.get(1).getCourierPartner());
    }
}

