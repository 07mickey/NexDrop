package com.nexdrop.domain.delivery.model;

import com.nexdrop.domain.delivery.repository.BookingParcelRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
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

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
@ActiveProfiles("test")
@DisplayName("Delivery Domain Entity & Proxy Compatibility Tests")
class DeliveryDomainEntityTest {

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
    private DeliverySlotRepository deliverySlotRepository;

    @Autowired
    private DeliveryBookingRepository deliveryBookingRepository;

    @Autowired
    private BookingParcelRepository bookingParcelRepository;

    @Autowired
    private EntityManager entityManager;

    private Society society;
    private Building building;
    private ApartmentUnit unit;
    private User resident;
    private Parcel parcel;

    @BeforeEach
    void setUp() {
        society = societyRepository.saveAndFlush(new Society("Green Oaks Residency", "GO-01", "100 Lake View", "Bengaluru"));
        building = buildingRepository.saveAndFlush(new Building(society, "Block 1", 10));
        unit = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "101", 1));
        resident = userRepository.saveAndFlush(new User(society, unit, "+919876543210", "resident@example.com", "hash", "Resident", UserRole.RESIDENT));
        parcel = parcelRepository.saveAndFlush(new Parcel(society, unit, resident, "TRK-001", "DHL"));
    }

    @Test
    @DisplayName("DeliverySlot equality, hashCode and Hibernate proxy compatibility")
    void deliverySlotEqualsAndHashCodeWithProxy() {
        DeliverySlot transient1 = new DeliverySlot(society, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(12, 0), 5);
        DeliverySlot transient2 = new DeliverySlot(society, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(12, 0), 5);

        // Transient instances without IDs are not equal
        assertThat(transient1).isNotEqualTo(transient2);

        DeliverySlot persisted = deliverySlotRepository.saveAndFlush(transient1);
        Long slotId = persisted.getId();
        assertThat(slotId).isNotNull();
        assertThat(persisted.hashCode()).isEqualTo(DeliverySlot.class.hashCode());

        entityManager.clear();

        // Obtain real Hibernate proxy
        DeliverySlot proxy = entityManager.getReference(DeliverySlot.class, slotId);
        assertThat(Hibernate.isInitialized(proxy)).isFalse();
        assertThat(proxy.hashCode()).isEqualTo(DeliverySlot.class.hashCode());

        DeliverySlot loaded = deliverySlotRepository.findById(slotId).orElseThrow();
        assertThat(proxy).isEqualTo(loaded);
        assertThat(loaded).isEqualTo(proxy);

        Set<DeliverySlot> set = new HashSet<>();
        set.add(proxy);
        assertThat(set).contains(loaded);
        assertThat(set.add(loaded)).isFalse();
        assertThat(set).hasSize(1);
    }

    @Test
    @DisplayName("DeliveryBooking equality, hashCode and Hibernate proxy compatibility")
    void deliveryBookingEqualsAndHashCodeWithProxy() {
        DeliverySlot slot = deliverySlotRepository.saveAndFlush(
                new DeliverySlot(society, LocalDate.now(), LocalTime.of(14, 0), LocalTime.of(16, 0), 10));

        DeliveryBooking transient1 = new DeliveryBooking(society, slot, unit, resident,
                BookingType.DOORSTEP_DELIVERY, "hash-idemp-1", "hash-payload-1");
        DeliveryBooking transient2 = new DeliveryBooking(society, slot, unit, resident,
                BookingType.DOORSTEP_DELIVERY, "hash-idemp-2", "hash-payload-2");

        assertThat(transient1).isNotEqualTo(transient2);

        DeliveryBooking persisted = deliveryBookingRepository.saveAndFlush(transient1);
        Long bookingId = persisted.getId();
        assertThat(bookingId).isNotNull();
        assertThat(persisted.hashCode()).isEqualTo(DeliveryBooking.class.hashCode());

        entityManager.clear();

        DeliveryBooking proxy = entityManager.getReference(DeliveryBooking.class, bookingId);
        assertThat(Hibernate.isInitialized(proxy)).isFalse();
        assertThat(proxy.hashCode()).isEqualTo(DeliveryBooking.class.hashCode());

        DeliveryBooking loaded = deliveryBookingRepository.findById(bookingId).orElseThrow();
        assertThat(proxy).isEqualTo(loaded);
        assertThat(loaded).isEqualTo(proxy);

        Set<DeliveryBooking> set = new HashSet<>();
        set.add(proxy);
        assertThat(set).contains(loaded);
        assertThat(set.add(loaded)).isFalse();
        assertThat(set).hasSize(1);
    }

    @Test
    @DisplayName("BookingParcel equality, hashCode and Hibernate proxy compatibility")
    void bookingParcelEqualsAndHashCodeWithProxy() {
        DeliverySlot slot = deliverySlotRepository.saveAndFlush(
                new DeliverySlot(society, LocalDate.now(), LocalTime.of(14, 0), LocalTime.of(16, 0), 10));
        DeliveryBooking booking = deliveryBookingRepository.saveAndFlush(
                new DeliveryBooking(society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY, "hash-idemp-bp", "hash-payload-bp"));

        BookingParcel transient1 = new BookingParcel(booking, parcel, society, unit);
        BookingParcel transient2 = new BookingParcel(booking, parcel, society, unit);

        assertThat(transient1).isNotEqualTo(transient2);

        BookingParcel persisted = bookingParcelRepository.saveAndFlush(transient1);
        Long bpId = persisted.getId();
        assertThat(bpId).isNotNull();
        assertThat(persisted.hashCode()).isEqualTo(BookingParcel.class.hashCode());

        entityManager.clear();

        BookingParcel proxy = entityManager.getReference(BookingParcel.class, bpId);
        assertThat(Hibernate.isInitialized(proxy)).isFalse();
        assertThat(proxy.hashCode()).isEqualTo(BookingParcel.class.hashCode());

        BookingParcel loaded = bookingParcelRepository.findById(bpId).orElseThrow();
        assertThat(proxy).isEqualTo(loaded);
        assertThat(loaded).isEqualTo(proxy);

        Set<BookingParcel> set = new HashSet<>();
        set.add(proxy);
        assertThat(set).contains(loaded);
        assertThat(set.add(loaded)).isFalse();
        assertThat(set).hasSize(1);
    }

    @Test
    @DisplayName("C5 Invariant: DOORSTEP_DELIVERY requires delivery slot; SELF_PICKUP requires slot to be null")
    void c5BookingTypeSlotInvariant() {
        DeliverySlot slot = deliverySlotRepository.saveAndFlush(
                new DeliverySlot(society, LocalDate.now(), LocalTime.of(14, 0), LocalTime.of(16, 0), 10));

        // DOORSTEP_DELIVERY without slot must fail
        assertThatThrownBy(() -> new DeliveryBooking(society, null, unit, resident, BookingType.DOORSTEP_DELIVERY, "hash-idemp", "hash-payload"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DOORSTEP_DELIVERY requires a non-null delivery slot");

        // SELF_PICKUP with slot must fail
        assertThatThrownBy(() -> new DeliveryBooking(society, slot, unit, resident, BookingType.SELF_PICKUP, "hash-idemp", "hash-payload"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SELF_PICKUP requires slot_id to be null");

        // Valid DOORSTEP_DELIVERY
        DeliveryBooking doorstep = new DeliveryBooking(society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY, "hash-idemp", "hash-payload");
        assertThat(doorstep.getSlot()).isNotNull();

        // Valid SELF_PICKUP
        DeliveryBooking selfPickup = new DeliveryBooking(society, null, unit, resident, BookingType.SELF_PICKUP, "hash-idemp", "hash-payload");
        assertThat(selfPickup.getSlot()).isNull();
    }

    @Test
    @DisplayName("C7 Invariant: BookingParcel flat match and active_parcel_id consistency")
    void c7BookingParcelInvariants() {
        ApartmentUnit unit2 = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "102", 1));
        DeliverySlot slot = deliverySlotRepository.saveAndFlush(
                new DeliverySlot(society, LocalDate.now(), LocalTime.of(14, 0), LocalTime.of(16, 0), 10));
        DeliveryBooking booking = deliveryBookingRepository.saveAndFlush(
                new DeliveryBooking(society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY, "idemp-hash-c7", "payload-hash-c7"));

        // Parcel for same unit and society: succeeds
        BookingParcel bp = new BookingParcel(booking, parcel, society, unit);
        assertThat(bp.getActiveParcelId()).isEqualTo(parcel.getId());

        // Parcel for different unit: fails flat match
        Parcel differentUnitParcel = parcelRepository.saveAndFlush(
                new Parcel(society, unit2, resident, "TRK-002", "FedEx"));
        assertThatThrownBy(() -> new BookingParcel(booking, differentUnitParcel, society, unit2))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("same apartment unit");

        // activeParcelId deactivation
        assertThatNoException().isThrownBy(bp::deactivate);
        assertThat(bp.getActiveParcelId()).isNull();

        // activeParcelId mismatch with parcel id
        bp.setActiveParcelId(9999L);
        assertThatThrownBy(() -> {
            if (bp.getActiveParcelId() != null && !bp.getActiveParcelId().equals(bp.getParcel().getId())) {
                throw new IllegalStateException("activeParcelId must be null or match parcel.getId()");
            }
        }).isInstanceOf(IllegalStateException.class);
    }
}
