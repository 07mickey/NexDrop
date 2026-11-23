package com.nexdrop.domain.delivery.model;

import com.nexdrop.domain.delivery.repository.DeliveryAssignmentRepository;
import com.nexdrop.domain.delivery.repository.DeliveryAttemptRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
@ActiveProfiles("test")
@DisplayName("DeliveryAssignment and DeliveryAttempt Domain Entity & Proxy Compatibility Tests")
class DeliveryAssignmentDomainEntityTest {

    @Autowired
    private SocietyRepository societyRepository;

    @Autowired
    private BuildingRepository buildingRepository;

    @Autowired
    private ApartmentUnitRepository unitRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DeliverySlotRepository deliverySlotRepository;

    @Autowired
    private DeliveryBookingRepository deliveryBookingRepository;

    @Autowired
    private DeliveryAssignmentRepository deliveryAssignmentRepository;

    @Autowired
    private DeliveryAttemptRepository deliveryAttemptRepository;

    @Autowired
    private EntityManager entityManager;

    private Society society;
    private Building building;
    private ApartmentUnit unit;
    private User resident;
    private User staff;
    private User runner;
    private DeliverySlot slot;
    private DeliveryBooking booking;

    @BeforeEach
    void setUp() {
        society = societyRepository.saveAndFlush(new Society("Green Oaks Residency", "GO-01", "100 Lake View", "Bengaluru"));
        building = buildingRepository.saveAndFlush(new Building(society, "Block 1", 10));
        unit = unitRepository.saveAndFlush(new ApartmentUnit(society, building, "101", 1));
        resident = userRepository.saveAndFlush(new User(society, unit, "+919876543210", "resident@example.com", "hash", "Resident", UserRole.RESIDENT));
        staff = userRepository.saveAndFlush(new User(society, null, "+919876543211", "reception@example.com", "hash", "Reception Staff", UserRole.RECEPTION));
        runner = userRepository.saveAndFlush(new User(society, null, "+919876543212", "runner@example.com", "hash", "Runner User", UserRole.RUNNER));

        slot = deliverySlotRepository.saveAndFlush(new DeliverySlot(society, LocalDate.now().plusDays(1), LocalTime.of(10, 0), LocalTime.of(12, 0), 5));
        booking = new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                "ca978112ca1bbdcafac231b39a23dc4da786eff8147c4e72b9807785afee48bb"
        );
        booking.setDeliveryNotes("Gate 1");
        booking = deliveryBookingRepository.saveAndFlush(booking);
    }

    @Test
    @DisplayName("DeliveryAssignment equality, hashCode and Hibernate proxy compatibility")
    void deliveryAssignmentEqualsAndHashCodeWithProxy() {
        DeliveryAssignment transient1 = new DeliveryAssignment(society, booking, runner, staff);
        DeliveryAssignment transient2 = new DeliveryAssignment(society, booking, runner, staff);

        // Transient entities without IDs are not equal
        assertThat(transient1).isNotEqualTo(transient2);

        DeliveryAssignment persisted = deliveryAssignmentRepository.saveAndFlush(transient1);
        Long id = persisted.getId();
        assertThat(id).isNotNull();
        assertThat(persisted.hashCode()).isEqualTo(DeliveryAssignment.class.hashCode());

        entityManager.clear();

        // Load via getReference (Hibernate proxy)
        DeliveryAssignment proxy = entityManager.getReference(DeliveryAssignment.class, id);
        assertThat(Hibernate.isInitialized(proxy)).isFalse();

        // Must be equal to itself and another reference of the same entity
        assertThat(proxy).isEqualTo(persisted);
        assertThat(persisted).isEqualTo(proxy);
        assertThat(proxy.hashCode()).isEqualTo(persisted.hashCode());

        // Set membership before and after proxy initialization
        Set<DeliveryAssignment> set = new HashSet<>();
        set.add(proxy);
        assertThat(set).contains(persisted);

        // Access getter to initialize proxy
        assertThat(proxy.getStatus()).isEqualTo(AssignmentStatus.ASSIGNED);
        assertThat(Hibernate.isInitialized(proxy)).isTrue();
        assertThat(set).contains(persisted);
    }

    @Test
    @DisplayName("DeliveryAssignment lifecycle transitions: complete and reassign")
    void deliveryAssignmentLifecycleTransitions() {
        DeliveryAssignment assignment = deliveryAssignmentRepository.saveAndFlush(
                new DeliveryAssignment(society, booking, runner, staff));

        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.ASSIGNED);
        assertThat(assignment.isActive()).isTrue();
        assertThat(assignment.getAssignedAt()).isNotNull();
        assertThat(assignment.getCompletedAt()).isNull();

        // Complete assignment
        assignment.complete();
        assertThat(assignment.getStatus()).isEqualTo(AssignmentStatus.COMPLETED);
        assertThat(assignment.isActive()).isFalse();
        assertThat(assignment.getCompletedAt()).isNotNull();

        // Reassign assignment
        DeliveryAssignment assignment2 = deliveryAssignmentRepository.saveAndFlush(
                new DeliveryAssignment(society, booking, runner, staff));
        assignment2.reassign();
        assertThat(assignment2.getStatus()).isEqualTo(AssignmentStatus.REASSIGNED);
        assertThat(assignment2.isActive()).isFalse();
        assertThat(assignment2.getCompletedAt()).isNotNull();
    }

    @Test
    @DisplayName("DeliveryAttempt equality, hashCode and Hibernate proxy compatibility")
    void deliveryAttemptEqualsAndHashCodeWithProxy() {
        DeliveryAssignment assignment = deliveryAssignmentRepository.saveAndFlush(
                new DeliveryAssignment(society, booking, runner, staff));

        DeliveryAttempt transient1 = new DeliveryAttempt(society, booking, assignment, runner, 1, AttemptStatus.SUCCESSFUL_HANDOVER, "Delivered");
        DeliveryAttempt transient2 = new DeliveryAttempt(society, booking, assignment, runner, 1, AttemptStatus.SUCCESSFUL_HANDOVER, "Delivered");

        assertThat(transient1).isNotEqualTo(transient2);

        DeliveryAttempt persisted = deliveryAttemptRepository.saveAndFlush(transient1);
        Long attemptId = persisted.getId();
        assertThat(attemptId).isNotNull();
        assertThat(persisted.hashCode()).isEqualTo(DeliveryAttempt.class.hashCode());

        entityManager.clear();

        DeliveryAttempt proxy = entityManager.getReference(DeliveryAttempt.class, attemptId);
        assertThat(Hibernate.isInitialized(proxy)).isFalse();

        assertThat(proxy).isEqualTo(persisted);
        assertThat(persisted).isEqualTo(proxy);
        assertThat(proxy.hashCode()).isEqualTo(persisted.hashCode());

        Set<DeliveryAttempt> set = new HashSet<>();
        set.add(proxy);
        assertThat(set).contains(persisted);

        assertThat(proxy.getAttemptStatus()).isEqualTo(AttemptStatus.SUCCESSFUL_HANDOVER);
        assertThat(Hibernate.isInitialized(proxy)).isTrue();
        assertThat(set).contains(persisted);
    }

    @Test
    @DisplayName("DeliveryAttempt validates C8 invariant: mismatched booking throws IllegalStateException")
    void deliveryAttemptValidatesC8MismatchedBooking() {
        DeliveryAssignment assignment = deliveryAssignmentRepository.saveAndFlush(
                new DeliveryAssignment(society, booking, runner, staff));

        DeliveryBooking otherBooking = deliveryBookingRepository.saveAndFlush(new DeliveryBooking(
                society, slot, unit, resident, BookingType.DOORSTEP_DELIVERY,
                "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff",
                "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        ));

        assertThatThrownBy(() -> new DeliveryAttempt(
                society, otherBooking, assignment, runner, 1, AttemptStatus.SUCCESSFUL_HANDOVER, "Mismatch"
        )).isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("Delivery attempt booking must match assigned booking (C8 invariant)");
    }

    @Test
    @DisplayName("DeliveryAttempt validates C8 invariant: mismatched runner throws IllegalStateException")
    void deliveryAttemptValidatesC8MismatchedRunner() {
        DeliveryAssignment assignment = deliveryAssignmentRepository.saveAndFlush(
                new DeliveryAssignment(society, booking, runner, staff));

        User otherRunner = userRepository.saveAndFlush(
                new User(society, null, "+919876543299", "otherrunner@example.com", "hash", "Other Runner", UserRole.RUNNER));

        assertThatThrownBy(() -> new DeliveryAttempt(
                society, booking, assignment, otherRunner, 1, AttemptStatus.SUCCESSFUL_HANDOVER, "Mismatch"
        )).isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("Delivery attempt runner must match assigned runner (C8 invariant)");
    }

    @Test
    @DisplayName("DeliveryAttempt validates C8 invariant: mismatched society throws IllegalStateException")
    void deliveryAttemptValidatesC8MismatchedSociety() {
        DeliveryAssignment assignment = deliveryAssignmentRepository.saveAndFlush(
                new DeliveryAssignment(society, booking, runner, staff));

        Society otherSociety = societyRepository.saveAndFlush(new Society("Blue Horizon", "BH-01", "Sea Road", "Mumbai"));

        assertThatThrownBy(() -> new DeliveryAttempt(
                otherSociety, booking, assignment, runner, 1, AttemptStatus.SUCCESSFUL_HANDOVER, "Mismatch"
        )).isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("Delivery attempt society must match assigned society (C8 invariant)");
    }
}
