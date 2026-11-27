package com.nexdrop.domain.delivery;

import com.nexdrop.domain.delivery.dto.BookingCreationCommand;
import com.nexdrop.domain.delivery.exception.MismatchedIdempotencyPayloadException;
import com.nexdrop.domain.delivery.model.BookingParcel;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.BookingType;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.model.DeliverySlot;
import com.nexdrop.domain.delivery.model.ItemDeliveryStatus;
import com.nexdrop.domain.delivery.repository.BookingParcelRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
import com.nexdrop.domain.delivery.service.BookingCancellationService;
import com.nexdrop.domain.delivery.service.BookingOrchestratorService;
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
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Live integration verification against MySQL 8.4.13 with ddl-auto: validate.
 * Verifies DeliverySlot, DeliveryBooking, BookingParcel persistence, and real MySQL constraint enforcement:
 * - Capacity Management: Concurrency-safe atomic updates
 * - Invariant C5: uk_booking_resident_idempotency and chk_booking_type_slot
 * - Invariant C6: Transaction boundary separation, replay resolution, and HTTP 409 conflict
 * - Invariant C7: uk_active_booking_parcel, chk_booking_parcel_active, and composite FK flat match
 */
@SpringBootTest(properties = "nexdrop.security.otp-master-key=hex:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = ".*mysql.*")
class MySqlDeliveryIntegrationVerificationTest {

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
        jdbcTemplate.update("DELETE FROM parcel_photos");
        jdbcTemplate.update("DELETE FROM parcel_intakes");
        jdbcTemplate.update("DELETE FROM parcel_history");
        jdbcTemplate.update("DELETE FROM parcels");
        jdbcTemplate.update("DELETE FROM staff_invitations");
        jdbcTemplate.update("DELETE FROM account_audit_logs");
        jdbcTemplate.update("DELETE FROM platform_audit_logs");
        jdbcTemplate.update("DELETE FROM society_registration_requests");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM apartment_units");
        jdbcTemplate.update("DELETE FROM buildings");
        jdbcTemplate.update("DELETE FROM societies");

        Integer bpCount = jdbcTemplate.queryForObject("SELECT count(*) FROM booking_parcels", Integer.class);
        Integer bCount = jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_bookings", Integer.class);
        Integer sCount = jdbcTemplate.queryForObject("SELECT count(*) FROM delivery_slots", Integer.class);
        Integer pCount = jdbcTemplate.queryForObject("SELECT count(*) FROM parcels", Integer.class);
        Integer uCount = jdbcTemplate.queryForObject("SELECT count(*) FROM users", Integer.class);

        assertThat(bpCount).isZero();
        assertThat(bCount).isZero();
        assertThat(sCount).isZero();
        assertThat(pCount).isZero();
        assertThat(uCount).isZero();
    }

    @Test
    @DisplayName("MySQL: Should persist and retrieve DeliverySlot, DeliveryBooking, and BookingParcel hierarchy with ddl-auto: validate")
    void shouldPersistAndRetrieveDeliveryHierarchyAgainstMySql() {
        Society society = societyRepository.save(new Society("Skyline Towers", "SK-01", "55 Park Road", "Bengaluru"));
        Building building = buildingRepository.save(new Building(society, "Tower 1", 12));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "502", 5));
        User resident = userRepository.save(new User(society, unit, "+919800011122", "resident@skyline.com",
                "$2a$10$hashedPw", "Rohit Verma", UserRole.RESIDENT));
        Parcel parcel = parcelRepository.save(new Parcel(society, unit, resident, "TRK-MYSQL-101", "Amazon"));

        DeliverySlot slot = deliverySlotRepository.save(
                new DeliverySlot(society, LocalDate.now().plusDays(2), LocalTime.of(17, 0), LocalTime.of(19, 0), 4));
        assertThat(slot.getId()).isNotNull();

        DeliveryBooking booking = new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                "ca978112ca1bbdcafac231b39a23dc4da786eff8147c4e72b9807785afee48bb"
        );
        booking.setDeliveryNotes("Leave with guard if ring unanswered");
        DeliveryBooking savedBooking = deliveryBookingRepository.save(booking);
        assertThat(savedBooking.getId()).isNotNull();

        BookingParcel bookingParcel = new BookingParcel(savedBooking, parcel, society, unit);
        bookingParcel.setItemDeliveryStatus(ItemDeliveryStatus.PENDING);
        BookingParcel savedBP = bookingParcelRepository.save(bookingParcel);
        assertThat(savedBP.getId()).isNotNull();
        assertThat(savedBP.getActiveParcelId()).isEqualTo(parcel.getId());

        // Verify retrieval through repositories
        DeliveryBooking retrieved = deliveryBookingRepository.findByIdAndSocietyId(savedBooking.getId(), society.getId()).orElseThrow();
        assertThat(retrieved.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(retrieved.getSlot().getId()).isEqualTo(slot.getId());

        List<BookingParcel> parcels = bookingParcelRepository.findBySocietyIdAndBookingId(society.getId(), savedBooking.getId());
        assertThat(parcels).hasSize(1);
        assertThat(parcels.get(0).getParcel().getId()).isEqualTo(parcel.getId());
    }

    @Test
    @DisplayName("MySQL: Should enforce Invariant C5 check constraint chk_booking_type_slot physically in database")
    void shouldEnforceC5BookingTypeSlotCheckConstraintOnMySql() {
        Society society = societyRepository.save(new Society("Soc C5", "C5-01", "Road", "City"));
        Building building = buildingRepository.save(new Building(society, "Bld", 2));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "101", 1));
        User resident = userRepository.save(new User(society, unit, "+919811002200", "c5@test.com", "hash", "User", UserRole.RESIDENT));
        DeliverySlot slot = deliverySlotRepository.save(
                new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 5));

        // 1. Violate: DOORSTEP_DELIVERY with slot_id NULL
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO delivery_bookings (society_id, slot_id, unit_id, resident_id, booking_type, " +
                        "idempotency_key_hash, request_payload_hash, status, created_at, updated_at) " +
                        "VALUES (?, NULL, ?, ?, 'DOORSTEP_DELIVERY', 'hash1', 'payload1', 'CONFIRMED', NOW(), NOW())",
                society.getId(), unit.getId(), resident.getId()
        )).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("chk_booking_type_slot");

        // 2. Violate: SELF_PICKUP with slot_id NOT NULL
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO delivery_bookings (society_id, slot_id, unit_id, resident_id, booking_type, " +
                        "idempotency_key_hash, request_payload_hash, status, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, 'SELF_PICKUP', 'hash2', 'payload2', 'CONFIRMED', NOW(), NOW())",
                society.getId(), slot.getId(), unit.getId(), resident.getId()
        )).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("chk_booking_type_slot");
    }

    @Test
    @DisplayName("MySQL: Should enforce Invariant C5 unique constraint uk_booking_resident_idempotency")
    void shouldEnforceC5UniqueIdempotencyKeyOnMySql() {
        Society society = societyRepository.save(new Society("Soc Idemp", "ID-01", "Road", "City"));
        Building building = buildingRepository.save(new Building(society, "Bld", 2));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "101", 1));
        User resident = userRepository.save(new User(society, unit, "+919811003300", "idemp@test.com", "hash", "User", UserRole.RESIDENT));
        DeliverySlot slot = deliverySlotRepository.save(
                new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 5));

        String keyHash = "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789";

        // First insert succeeds
        deliveryBookingRepository.saveAndFlush(new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY, keyHash, "payload-hash-1"));

        // Second insert with same society, resident, keyHash must fail with duplicate key
        assertThatThrownBy(() -> deliveryBookingRepository.saveAndFlush(new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY, keyHash, "payload-hash-2")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_booking_resident_idempotency");
    }

    @Test
    @DisplayName("MySQL: Should enforce Invariant C7 active_parcel_id check, unique constraint, and composite FK flat match")
    void shouldEnforceC7ActiveParcelConstraintsOnMySql() {
        Society society = societyRepository.save(new Society("Soc C7", "C7-01", "Road", "City"));
        Building building = buildingRepository.save(new Building(society, "Bld", 2));
        ApartmentUnit unit1 = unitRepository.save(new ApartmentUnit(society, building, "101", 1));
        ApartmentUnit unit2 = unitRepository.save(new ApartmentUnit(society, building, "102", 1));
        User resident = userRepository.save(new User(society, unit1, "+919811004400", "c7@test.com", "hash", "User", UserRole.RESIDENT));
        DeliverySlot slot = deliverySlotRepository.save(
                new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 5));

        Parcel parcel1 = parcelRepository.save(new Parcel(society, unit1, resident, "TRK-C7-1", "Amazon"));
        Parcel parcel2 = parcelRepository.save(new Parcel(society, unit2, resident, "TRK-C7-2", "BlueDart"));

        DeliveryBooking booking = deliveryBookingRepository.saveAndFlush(new DeliveryBooking(
                society, slot, unit1, resident, BookingType.DOORSTEP_DELIVERY, "c7-key-1", "payload-1"));

        // 1. Violate: chk_booking_parcel_active (active_parcel_id != parcel_id)
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO booking_parcels (booking_id, parcel_id, society_id, unit_id, active_parcel_id, " +
                        "item_delivery_status, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, 'PENDING', NOW(), NOW())",
                booking.getId(), parcel1.getId(), society.getId(), unit1.getId(), 99999L
        )).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("chk_booking_parcel_active");

        // 2. Violate: fk_booking_parcels_parcel_society_unit (flat match: bundling parcel from unit 102 into booking for unit 101)
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO booking_parcels (booking_id, parcel_id, society_id, unit_id, active_parcel_id, " +
                        "item_delivery_status, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, 'PENDING', NOW(), NOW())",
                booking.getId(), parcel2.getId(), society.getId(), unit1.getId(), parcel2.getId()
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_booking_parcels_parcel_society_unit");

        // 3. Violate: uk_active_booking_parcel (two active bookings for the same parcel)
        bookingParcelRepository.saveAndFlush(new BookingParcel(booking, parcel1, society, unit1));

        DeliveryBooking booking2 = deliveryBookingRepository.saveAndFlush(new DeliveryBooking(
                society, slot, unit1, resident, BookingType.DOORSTEP_DELIVERY, "c7-key-2", "payload-2"));

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO booking_parcels (booking_id, parcel_id, society_id, unit_id, active_parcel_id, " +
                        "item_delivery_status, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, 'PENDING', NOW(), NOW())",
                booking2.getId(), parcel1.getId(), society.getId(), unit1.getId(), parcel1.getId()
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_active_booking_parcel");
    }

    @Test
    @DisplayName("MySQL: Concurrency-safe slot capacity management prevents oversubscription under multi-threaded load")
    void shouldSafelyManageSlotCapacityUnderConcurrentLoadOnMySql() throws Exception {
        Society society = societyRepository.save(new Society("Soc Concurrency", "CONC-01", "Road", "City"));
        int capacity = 5;
        DeliverySlot slot = deliverySlotRepository.save(
                new DeliverySlot(society, LocalDate.now().plusDays(3), LocalTime.of(14, 0), LocalTime.of(16, 0), capacity));

        int totalThreads = 15;
        ExecutorService executor = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < totalThreads; i++) {
            futures.add(executor.submit(() -> {
                try {
                    startLatch.await();
                    Integer updated = transactionTemplate.execute(status ->
                            deliverySlotRepository.incrementBookedCountIfUnderCapacity(slot.getId(), society.getId())
                    );
                    if (updated != null && updated == 1) {
                        successCount.incrementAndGet();
                    } else {
                        failureCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    failureCount.incrementAndGet();
                }
            }));
        }

        startLatch.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        executor.shutdown();

        // Exactly 5 threads must succeed, 10 must fail
        assertThat(successCount.get()).isEqualTo(capacity);
        assertThat(failureCount.get()).isEqualTo(totalThreads - capacity);

        DeliverySlot reloaded = deliverySlotRepository.findById(slot.getId()).orElseThrow();
        assertThat(reloaded.getBookedCount()).isEqualTo(capacity);
    }

    @Test
    @DisplayName("MySQL: End-to-end booking orchestration, C6 idempotent replay, and cancellation")
    void shouldOrchestrateBookingAndIdempotentReplayAndCancellationOnMySql() {
        Society society = societyRepository.save(new Society("Soc Orchestrator", "ORCH-01", "Road", "City"));
        Building building = buildingRepository.save(new Building(society, "Bld", 2));
        ApartmentUnit unit = unitRepository.save(new ApartmentUnit(society, building, "101", 1));
        User resident = userRepository.save(new User(society, unit, "+919811005500", "orch@test.com", "hash", "User", UserRole.RESIDENT));
        Parcel parcel = parcelRepository.save(new Parcel(society, unit, resident, "TRK-ORCH-1", "FedEx"));
        DeliverySlot slot = deliverySlotRepository.save(
                new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 2));

        String idempKey = "my-unique-client-idemp-key-100";
        String payloadHash = "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2";

        BookingCreationCommand cmd = new BookingCreationCommand(
                society.getId(), resident.getId(), unit.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel.getId()), idempKey, payloadHash, "Gate code #1234");

        // 1. Initial creation
        DeliveryBooking created = orchestratorService.bookDelivery(cmd);
        assertThat(created).isNotNull();
        assertThat(created.getId()).isNotNull();
        assertThat(deliverySlotRepository.findById(slot.getId()).orElseThrow().getBookedCount()).isEqualTo(1);

        // 2. Replay with identical payload hash
        DeliveryBooking replayed = orchestratorService.bookDelivery(cmd);
        assertThat(replayed.getId()).isEqualTo(created.getId());
        assertThat(deliverySlotRepository.findById(slot.getId()).orElseThrow().getBookedCount()).isEqualTo(1);

        // 3. Replay with mismatched payload hash -> HTTP 409
        String differentPayloadHash = "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff";
        BookingCreationCommand tamperedCmd = new BookingCreationCommand(
                society.getId(), resident.getId(), unit.getId(), BookingType.DOORSTEP_DELIVERY,
                slot.getId(), List.of(parcel.getId()), idempKey, differentPayloadHash, "Tampered");

        assertThatThrownBy(() -> orchestratorService.bookDelivery(tamperedCmd))
                .isInstanceOf(MismatchedIdempotencyPayloadException.class)
                .hasMessageContaining("mismatched request payload hash");

        // 4. Cancellation
        DeliveryBooking cancelled = cancellationService.cancelBooking(society.getId(), created.getId());
        assertThat(cancelled.getStatus()).isEqualTo(BookingStatus.CANCELLED);

        // Slot released
        assertThat(deliverySlotRepository.findById(slot.getId()).orElseThrow().getBookedCount()).isEqualTo(0);

        // Bundled parcel deactivated
        List<BookingParcel> parcels = bookingParcelRepository.findByBookingId(created.getId());
        assertThat(parcels).allMatch(bp -> bp.getActiveParcelId() == null);
    }
}
