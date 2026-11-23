package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.dto.BookingCreationCommand;
import com.nexdrop.domain.delivery.exception.DuplicateActiveParcelBookingException;
import com.nexdrop.domain.delivery.exception.IllegalBookingStateException;
import com.nexdrop.domain.delivery.exception.InvalidBookingConfigurationException;
import com.nexdrop.domain.delivery.exception.MismatchedIdempotencyPayloadException;
import com.nexdrop.domain.delivery.exception.SlotCapacityExceededException;
import com.nexdrop.domain.delivery.model.BookingParcel;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.BookingType;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.model.DeliverySlot;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Booking Services Integration & Invariant Tests (C5, C6, C7 and Capacity)")
class BookingServiceTest {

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
    private BookingOrchestratorService orchestratorService;
    @Autowired
    private BookingCancellationService cancellationService;

    private Society society;
    private Building building;
    private ApartmentUnit unit1;
    private ApartmentUnit unit2;
    private User resident;
    private DeliverySlot slot;
    private Parcel parcel1;
    private Parcel parcel2;

    @BeforeEach
    void setUp() {
        tearDown();
        society = societyRepository.saveAndFlush(new Society("Palm Meadows", "PM-01", "Outer Ring Road", "Bengaluru"));
        building = buildingRepository.saveAndFlush(new Building(society, "Tower 1", 10));
        unit1 = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "101", 1));
        unit2 = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "102", 1));
        resident = userRepository.saveAndFlush(new User(society, unit1, "+919876543210", "res@pm.com", "hash", "Resident", UserRole.RESIDENT));
        slot = deliverySlotRepository.saveAndFlush(
                new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(18, 0), LocalTime.of(20, 0), 2));
        parcel1 = parcelRepository.saveAndFlush(new Parcel(society, unit1, resident, "TRK-001", "Amazon"));
        parcel2 = parcelRepository.saveAndFlush(new Parcel(society, unit1, resident, "TRK-002", "Flipkart"));
    }

    @AfterEach
    void tearDown() {
        bookingParcelRepository.deleteAll();
        deliveryBookingRepository.deleteAll();
        deliverySlotRepository.deleteAll();
        parcelRepository.deleteAll();
        userRepository.deleteAll();
        unitRepository.deleteAll();
        buildingRepository.deleteAll();
        societyRepository.deleteAll();
    }

    @Test
    @DisplayName("Successful doorstep booking creation atomically increments slot booked_count and bundles parcels")
    void successfulDoorstepBookingCreation() {
        BookingCreationCommand cmd = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel1.getId(), parcel2.getId()),
                "idemp-hash-1", "payload-hash-1", "Leave near shoe rack");

        DeliveryBooking created = orchestratorService.bookDelivery(cmd);

        assertThat(created).isNotNull();
        assertThat(created.getId()).isNotNull();
        assertThat(created.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(created.getBookingType()).isEqualTo(BookingType.DOORSTEP_DELIVERY);

        // Verify slot capacity incremented in database
        DeliverySlot reloadedSlot = deliverySlotRepository.findById(slot.getId()).orElseThrow();
        assertThat(reloadedSlot.getBookedCount()).isEqualTo(1);

        // Verify bundled parcels
        List<BookingParcel> bundled = bookingParcelRepository.findByBookingId(created.getId());
        assertThat(bundled).hasSize(2);
        assertThat(bundled).allMatch(bp -> bp.getActiveParcelId() != null);
    }

    @Test
    @DisplayName("Slot capacity limit enforcement prevents oversubscription")
    void slotCapacityLimitExceeded() {
        // First booking takes capacity 1 of 2
        BookingCreationCommand cmd1 = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel1.getId()), "idemp-slot-1", "payload-1", null);
        orchestratorService.bookDelivery(cmd1);

        // Second booking takes capacity 2 of 2
        BookingCreationCommand cmd2 = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel2.getId()), "idemp-slot-2", "payload-2", null);
        orchestratorService.bookDelivery(cmd2);

        DeliverySlot reloadedSlot = deliverySlotRepository.findById(slot.getId()).orElseThrow();
        assertThat(reloadedSlot.getBookedCount()).isEqualTo(2);

        // Third booking attempts to exceed limit of 2 -> must fail
        Parcel parcel3 = parcelRepository.saveAndFlush(new Parcel(society, unit1, resident, "TRK-003", "BlueDart"));
        BookingCreationCommand cmd3 = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel3.getId()), "idemp-slot-3", "payload-3", null);

        assertThatThrownBy(() -> orchestratorService.bookDelivery(cmd3))
                .isInstanceOf(SlotCapacityExceededException.class)
                .hasMessageContaining("Slot capacity exceeded");

        // Ensure slot count remains 2
        reloadedSlot = deliverySlotRepository.findById(slot.getId()).orElseThrow();
        assertThat(reloadedSlot.getBookedCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("C6 Invariant: Duplicate idempotency key with matching payload hash performs idempotent replay")
    void c6IdempotentReplay() {
        BookingCreationCommand cmd1 = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel1.getId()), "replay-key-1", "canonical-payload-hash-1", "First request");

        DeliveryBooking first = orchestratorService.bookDelivery(cmd1);

        DeliverySlot reloadedSlot = deliverySlotRepository.findById(slot.getId()).orElseThrow();
        assertThat(reloadedSlot.getBookedCount()).isEqualTo(1);

        // Repeated request with exact same idempotency key and payload hash
        BookingCreationCommand cmd2 = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel1.getId()), "replay-key-1", "canonical-payload-hash-1", "Repeated request");

        DeliveryBooking replayed = orchestratorService.bookDelivery(cmd2);

        // Must return existing booking without incrementing slot capacity or creating duplicate booking
        assertThat(replayed.getId()).isEqualTo(first.getId());
        reloadedSlot = deliverySlotRepository.findById(slot.getId()).orElseThrow();
        assertThat(reloadedSlot.getBookedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("C6 Invariant: Reused idempotency key with different payload hash throws MismatchedIdempotencyPayloadException (409)")
    void c6IdempotencyPayloadMismatchConflict() {
        BookingCreationCommand cmd1 = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel1.getId()), "reused-key-1", "payload-hash-original", null);

        orchestratorService.bookDelivery(cmd1);

        // Reused key with different payload hash
        BookingCreationCommand cmd2 = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel2.getId()), "reused-key-1", "payload-hash-tampered", null);

        assertThatThrownBy(() -> orchestratorService.bookDelivery(cmd2))
                .isInstanceOf(MismatchedIdempotencyPayloadException.class)
                .hasMessageContaining("mismatched request payload hash");
    }

    @Test
    @DisplayName("C7 Invariant: Parcel cannot be booked in multiple active bookings simultaneously")
    void c7DuplicateActiveParcelBooking() {
        BookingCreationCommand cmd1 = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel1.getId()), "idemp-p1", "payload-p1", null);

        orchestratorService.bookDelivery(cmd1);

        // Attempt to book parcel1 again in a different booking
        BookingCreationCommand cmd2 = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel1.getId()), "idemp-p2", "payload-p2", null);

        assertThatThrownBy(() -> orchestratorService.bookDelivery(cmd2))
                .isInstanceOf(DuplicateActiveParcelBookingException.class)
                .hasMessageContaining("already active in another booking");
    }

    @Test
    @DisplayName("C7 Invariant: Bundling parcel from a different apartment unit violates flat match")
    void c7FlatMatchViolation() {
        Parcel crossFlatParcel = parcelRepository.saveAndFlush(
                new Parcel(society, unit2, resident, "TRK-CROSS", "Delhivery"));

        BookingCreationCommand cmd = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(crossFlatParcel.getId()), "idemp-cross", "payload-cross", null);

        assertThatThrownBy(() -> orchestratorService.bookDelivery(cmd))
                .isInstanceOf(InvalidBookingConfigurationException.class)
                .hasMessageContaining("C7 flat match violation");
    }

    @Test
    @DisplayName("Atomic cancellation decrements slot capacity and releases active parcels")
    void atomicCancellationAndSlotRelease() {
        BookingCreationCommand cmd = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel1.getId()), "idemp-cancel-1", "payload-cancel-1", null);

        DeliveryBooking booking = orchestratorService.bookDelivery(cmd);
        assertThat(deliverySlotRepository.findById(slot.getId()).orElseThrow().getBookedCount()).isEqualTo(1);

        // Cancel booking
        DeliveryBooking cancelled = cancellationService.cancelBooking(society.getId(), booking.getId());

        assertThat(cancelled.getStatus()).isEqualTo(BookingStatus.CANCELLED);

        // Verify slot count decremented back to 0
        assertThat(deliverySlotRepository.findById(slot.getId()).orElseThrow().getBookedCount()).isEqualTo(0);

        // Verify bundled parcels deactivated
        List<BookingParcel> parcels = bookingParcelRepository.findByBookingId(booking.getId());
        assertThat(parcels).allMatch(bp -> bp.getActiveParcelId() == null);

        // Released parcel can now be booked in a new booking!
        BookingCreationCommand rebookCmd = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel1.getId()), "idemp-rebook-1", "payload-rebook-1", null);

        DeliveryBooking rebooked = orchestratorService.bookDelivery(rebookCmd);
        assertThat(rebooked).isNotNull();
        assertThat(rebooked.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    @DisplayName("Repeated cancellation of already cancelled booking throws IllegalBookingStateException")
    void repeatedCancellationThrows() {
        BookingCreationCommand cmd = new BookingCreationCommand(
                society.getId(), resident.getId(), unit1.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel1.getId()), "idemp-cancel-2", "payload-cancel-2", null);

        DeliveryBooking booking = orchestratorService.bookDelivery(cmd);
        cancellationService.cancelBooking(society.getId(), booking.getId());

        // Repeated cancellation must fail
        assertThatThrownBy(() -> cancellationService.cancelBooking(society.getId(), booking.getId()))
                .isInstanceOf(IllegalBookingStateException.class)
                .hasMessageContaining("Cannot cancel booking with id " + booking.getId());
    }
}
