package com.nexdrop.config;

import com.nexdrop.domain.delivery.model.AssignmentStatus;
import com.nexdrop.domain.delivery.model.BookingParcel;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.model.BookingType;
import com.nexdrop.domain.delivery.model.DeliveryAssignment;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.model.DeliverySlot;
import com.nexdrop.domain.delivery.model.ItemDeliveryStatus;
import com.nexdrop.domain.delivery.repository.BookingParcelRepository;
import com.nexdrop.domain.delivery.repository.DeliveryAssignmentRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
import com.nexdrop.domain.delivery.repository.HandoverOtpRepository;
import com.nexdrop.domain.parcel.model.DeliveryRestriction;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelHistory;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Seeds local demonstration data only when the explicit "demo" profile is activated.
 * Provisions multi-tier residential units, realistic residents, parcels across all lifecycle states,
 * append-only custody history timelines, delivery bookings, and runner assignments.
 * Fully idempotent: safe against repeated runs and never overwrites or deletes existing application data.
 */
@Component
@Profile("demo")
public class DemoDataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final SocietyRepository societyRepository;
    private final BuildingRepository buildingRepository;
    private final ApartmentUnitRepository unitRepository;
    private final UserRepository userRepository;
    private final DeliverySlotRepository slotRepository;
    private final ParcelRepository parcelRepository;
    private final ParcelHistoryRepository parcelHistoryRepository;
    private final DeliveryBookingRepository bookingRepository;
    private final DeliveryAssignmentRepository assignmentRepository;
    private final BookingParcelRepository bookingParcelRepository;
    private final HandoverOtpRepository handoverOtpRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoDataInitializer(SocietyRepository societyRepository,
                               BuildingRepository buildingRepository,
                               ApartmentUnitRepository unitRepository,
                               UserRepository userRepository,
                               DeliverySlotRepository slotRepository,
                               ParcelRepository parcelRepository,
                               ParcelHistoryRepository parcelHistoryRepository,
                               DeliveryBookingRepository bookingRepository,
                               DeliveryAssignmentRepository assignmentRepository,
                               BookingParcelRepository bookingParcelRepository,
                               HandoverOtpRepository handoverOtpRepository,
                               PasswordEncoder passwordEncoder) {
        this.societyRepository = societyRepository;
        this.buildingRepository = buildingRepository;
        this.unitRepository = unitRepository;
        this.userRepository = userRepository;
        this.slotRepository = slotRepository;
        this.parcelRepository = parcelRepository;
        this.parcelHistoryRepository = parcelHistoryRepository;
        this.bookingRepository = bookingRepository;
        this.assignmentRepository = assignmentRepository;
        this.bookingParcelRepository = bookingParcelRepository;
        this.handoverOtpRepository = handoverOtpRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void onApplicationReady() {
        log.info("Demo profile active. Ensuring comprehensive presentation-ready demo dataset exists...");

        // 1. Idempotent Demo Society
        Society society = societyRepository.findByCode("PO-01")
                .orElseGet(() -> societyRepository.save(new Society(
                        "Prestige Oasis", "PO-01", "Whitefield Main Road", "Bangalore")));

        // 2. Idempotent Demo Building (Tower B)
        Society finalSociety = society;
        Building building = buildingRepository.findBySocietyIdAndName(society.getId(), "Tower B")
                .orElseGet(() -> buildingRepository.save(new Building(finalSociety, "Tower B", 12)));

        // 3. Multi-tier Residential Apartment Units across Floors 1, 2, 3, 4
        ApartmentUnit unit101 = seedUnitIfNotExists(finalSociety, building, "101", 1);
        ApartmentUnit unit102 = seedUnitIfNotExists(finalSociety, building, "102", 1);
        ApartmentUnit unit201 = seedUnitIfNotExists(finalSociety, building, "201", 2);
        ApartmentUnit unit202 = seedUnitIfNotExists(finalSociety, building, "202", 2);
        ApartmentUnit unit301 = seedUnitIfNotExists(finalSociety, building, "301", 3);
        ApartmentUnit unit304 = seedUnitIfNotExists(finalSociety, building, "304", 3); // Primary demo flat
        ApartmentUnit unit401 = seedUnitIfNotExists(finalSociety, building, "401", 4);
        ApartmentUnit unit402 = seedUnitIfNotExists(finalSociety, building, "402", 4);

        // 4. Primary Role Accounts (Matching frontend demo shortcuts)
        User receptionStaff = seedUserIfNotExists(society, null, "+919100000001", "reception@po.com", "StaffPass123!", "Staff Desk", UserRole.RECEPTION);
        User residentVikram = seedUserIfNotExists(society, unit304, "+919200000002", "resident@po.com", "ResidentPass123!", "Vikram Sen", UserRole.RESIDENT);
        User runnerRamesh = seedUserIfNotExists(society, null, "+919300000003", "runner@po.com", "RunnerPass123!", "Ramesh Kumar", UserRole.RUNNER);
        User adminManager = seedUserIfNotExists(society, null, "+919400000004", "admin@po.com", "AdminPass123!", "Society Manager", UserRole.ADMIN);

        // Additional Fictional Residents on other floors
        User residentAnanya = seedUserIfNotExists(society, unit101, "+919200000011", "ananya@po.com", "ResidentPass123!", "Ananya Sharma", UserRole.RESIDENT);
        User residentRohan = seedUserIfNotExists(society, unit201, "+919200000021", "rohan@po.com", "ResidentPass123!", "Rohan Verma", UserRole.RESIDENT);
        User residentPriya = seedUserIfNotExists(society, unit301, "+919200000031", "priya@po.com", "ResidentPass123!", "Priya Patel", UserRole.RESIDENT);
        User residentArvind = seedUserIfNotExists(society, unit402, "+919200000042", "arvind@po.com", "ResidentPass123!", "Dr. Arvind Menon", UserRole.RESIDENT);

        // 5. Idempotent Delivery Slots for today and upcoming 7 days
        LocalDate today = LocalDate.now();
        DeliverySlot todaySlotEvening = null;
        for (int i = 0; i <= 7; i++) {
            LocalDate slotDate = today.plusDays(i);
            LocalTime eveningStart = LocalTime.of(18, 0);
            LocalTime eveningEnd = LocalTime.of(20, 0);
            if (!slotRepository.existsBySocietyIdAndSlotDateAndStartTimeAndEndTime(society.getId(), slotDate, eveningStart, eveningEnd)) {
                DeliverySlot created = slotRepository.save(new DeliverySlot(society, slotDate, eveningStart, eveningEnd, 10));
                if (i == 0) todaySlotEvening = created;
            } else if (i == 0) {
                todaySlotEvening = slotRepository.findBySocietyIdAndSlotDateAndIsActiveTrueOrderByStartTimeAsc(society.getId(), today).stream().findFirst().orElse(null);
            }

            LocalTime nightStart = LocalTime.of(20, 0);
            LocalTime nightEnd = LocalTime.of(21, 30);
            if (!slotRepository.existsBySocietyIdAndSlotDateAndStartTimeAndEndTime(society.getId(), slotDate, nightStart, nightEnd)) {
                slotRepository.save(new DeliverySlot(society, slotDate, nightStart, nightEnd, 10));
            }
        }

        // 6. Realistic Parcel Records Covering All Lifecycle States
        // PARCEL 1: Primary Demo Walkthrough Parcel (Held at Desk / RACK-B2)
        Parcel p1 = seedParcelIfNotExists(society, unit304, residentVikram, "ND-PO-8821", "Amazon Logistics", "Apple Store Official",
                "MacBook Pro M3 Sleeve & USB-C Hub", DeliveryRestriction.STANDARD, ParcelStatus.READY_FOR_PICKUP, "RACK-B2",
                today.minusDays(1), LocalDateTime.now().minusHours(3), null);
        seedHistoryIfNotExists(society, p1, ParcelStatus.EXPECTED, ParcelStatus.RECEIVED_AT_RECEPTION, receptionStaff, UserRole.RECEPTION,
                "Commercial courier arrived at society gate. Reception staff completed barcode intake scan at desk.");
        seedHistoryIfNotExists(society, p1, ParcelStatus.RECEIVED_AT_RECEPTION, ParcelStatus.READY_FOR_PICKUP, receptionStaff, UserRole.RECEPTION,
                "Parcel moved into 24/7 CCTV custody vault and slotted into shelf bin RACK-B2. Push notification dispatched to resident.");

        // PARCEL 2: Scheduled for Doorstep Delivery Tonight (Unit 304)
        Parcel p2 = seedParcelIfNotExists(society, unit304, residentVikram, "ND-PO-8822", "BlueDart Express", "Sony Electronics India",
                "Noise-Cancelling Headphones WH-1000XM5", DeliveryRestriction.STANDARD, ParcelStatus.SCHEDULED_FOR_DELIVERY, "RACK-B2",
                today.minusDays(1), LocalDateTime.now().minusHours(5), null);
        seedHistoryIfNotExists(society, p2, ParcelStatus.EXPECTED, ParcelStatus.RECEIVED_AT_RECEPTION, receptionStaff, UserRole.RECEPTION,
                "Intake recorded at ground reception desk.");
        seedHistoryIfNotExists(society, p2, ParcelStatus.RECEIVED_AT_RECEPTION, ParcelStatus.READY_FOR_PICKUP, receptionStaff, UserRole.RECEPTION,
                "Secured on shelf RACK-B2 in custody vault.");
        seedHistoryIfNotExists(society, p2, ParcelStatus.READY_FOR_PICKUP, ParcelStatus.SCHEDULED_FOR_DELIVERY, residentVikram, UserRole.RESIDENT,
                "Resident Vikram Sen requested scheduled evening doorstep run (18:00 - 20:00).");

        // PARCEL 3: Successfully Delivered Yesterday (Unit 304)
        Parcel p3 = seedParcelIfNotExists(society, unit304, residentVikram, "ND-PO-8823", "Flipkart Logistics", "Nike India",
                "Air Zoom Pegasus Running Shoes (Size 10)", DeliveryRestriction.STANDARD, ParcelStatus.DELIVERED_TO_DOORSTEP, "RACK-B2",
                today.minusDays(2), LocalDateTime.now().minusDays(1).minusHours(4), LocalDateTime.now().minusDays(1).minusHours(1));
        seedHistoryIfNotExists(society, p3, ParcelStatus.EXPECTED, ParcelStatus.RECEIVED_AT_RECEPTION, receptionStaff, UserRole.RECEPTION,
                "Intake recorded at ground reception desk.");
        seedHistoryIfNotExists(society, p3, ParcelStatus.RECEIVED_AT_RECEPTION, ParcelStatus.READY_FOR_PICKUP, receptionStaff, UserRole.RECEPTION,
                "Secured in storage rack.");
        seedHistoryIfNotExists(society, p3, ParcelStatus.READY_FOR_PICKUP, ParcelStatus.SCHEDULED_FOR_DELIVERY, residentVikram, UserRole.RESIDENT,
                "Doorstep delivery requested.");
        seedHistoryIfNotExists(society, p3, ParcelStatus.SCHEDULED_FOR_DELIVERY, ParcelStatus.OUT_FOR_DELIVERY, runnerRamesh, UserRole.RUNNER,
                "Runner Ramesh Kumar collected package from vault and entered elevator for Floor 3 run.");
        seedHistoryIfNotExists(society, p3, ParcelStatus.OUT_FOR_DELIVERY, ParcelStatus.DELIVERED_TO_DOORSTEP, runnerRamesh, UserRole.RUNNER,
                "Doorstep handover completed at Unit 304. Cryptographic 4-digit OTP verified successfully.");

        // PARCEL 4: Expected Pre-Registered Courier (Unit 304)
        Parcel p4 = seedParcelIfNotExists(society, unit304, residentVikram, "ND-PO-8824", "DHL Express", "Supreme Court Advocates",
                "Confidential Property Documentation", DeliveryRestriction.STANDARD, ParcelStatus.EXPECTED, null,
                today.plusDays(1), null, null);
        seedHistoryIfNotExists(society, p4, ParcelStatus.EXPECTED, ParcelStatus.EXPECTED, residentVikram, UserRole.RESIDENT,
                "Resident pre-registered incoming high-priority legal courier for reception custody.");

        // PARCEL 5: Just Arrived at Reception Bay (Unit 101, Ananya)
        Parcel p5 = seedParcelIfNotExists(society, unit101, residentAnanya, "ND-PO-7711", "Myntra Logistics", "FabIndia Official",
                "Festive Handloom Silk Kurta Set", DeliveryRestriction.STANDARD, ParcelStatus.RECEIVED_AT_RECEPTION, "INTAKE-BAY-1",
                today, LocalDateTime.now().minusMinutes(45), null);
        seedHistoryIfNotExists(society, p5, ParcelStatus.EXPECTED, ParcelStatus.RECEIVED_AT_RECEPTION, receptionStaff, UserRole.RECEPTION,
                "Commercial delivery vehicle arrived at gate. Package accepted and barcode logged at reception desk.");

        // PARCEL 6: Held in Storage Vault (Unit 101, Ananya)
        Parcel p6 = seedParcelIfNotExists(society, unit101, residentAnanya, "ND-PO-7712", "Delhivery Express", "Zara Lifestyle",
                "Tailored Winter Overcoat", DeliveryRestriction.STANDARD, ParcelStatus.READY_FOR_PICKUP, "RACK-A1",
                today.minusDays(1), LocalDateTime.now().minusHours(8), null);
        seedHistoryIfNotExists(society, p6, ParcelStatus.EXPECTED, ParcelStatus.RECEIVED_AT_RECEPTION, receptionStaff, UserRole.RECEPTION,
                "Package received from courier.");
        seedHistoryIfNotExists(society, p6, ParcelStatus.RECEIVED_AT_RECEPTION, ParcelStatus.READY_FOR_PICKUP, receptionStaff, UserRole.RECEPTION,
                "Stored in custody rack RACK-A1.");

        // PARCEL 7: Active Runner Run (Unit 201, Rohan)
        Parcel p7 = seedParcelIfNotExists(society, unit201, residentRohan, "ND-PO-6621", "Shadowfax", "Croma Electronics",
                "Minimalist Smart LED Desk Lamp", DeliveryRestriction.STANDARD, ParcelStatus.OUT_FOR_DELIVERY, "RACK-A2",
                today.minusDays(1), LocalDateTime.now().minusHours(6), null);
        seedHistoryIfNotExists(society, p7, ParcelStatus.EXPECTED, ParcelStatus.RECEIVED_AT_RECEPTION, receptionStaff, UserRole.RECEPTION,
                "Package received from courier.");
        seedHistoryIfNotExists(society, p7, ParcelStatus.RECEIVED_AT_RECEPTION, ParcelStatus.READY_FOR_PICKUP, receptionStaff, UserRole.RECEPTION,
                "Stored in custody rack RACK-A2.");
        seedHistoryIfNotExists(society, p7, ParcelStatus.READY_FOR_PICKUP, ParcelStatus.SCHEDULED_FOR_DELIVERY, residentRohan, UserRole.RESIDENT,
                "Doorstep delivery run requested.");
        seedHistoryIfNotExists(society, p7, ParcelStatus.SCHEDULED_FOR_DELIVERY, ParcelStatus.OUT_FOR_DELIVERY, runnerRamesh, UserRole.RUNNER,
                "Runner Ramesh Kumar collected package from vault. Transit in progress to Floor 2.");

        // PARCEL 8: Delivered (Unit 201, Rohan)
        Parcel p8 = seedParcelIfNotExists(society, unit201, residentRohan, "ND-PO-6622", "BlueDart Express", "Blue Tokai Coffee",
                "Specialty Arabica Roasted Whole Beans (1kg)", DeliveryRestriction.STANDARD, ParcelStatus.DELIVERED_TO_DOORSTEP, "RACK-A2",
                today.minusDays(3), LocalDateTime.now().minusDays(2), LocalDateTime.now().minusDays(2).plusHours(2));
        seedHistoryIfNotExists(society, p8, ParcelStatus.EXPECTED, ParcelStatus.DELIVERED_TO_DOORSTEP, runnerRamesh, UserRole.RUNNER,
                "Delivered to Unit 201 with verified OTP match.");

        // PARCEL 9: In Storage (Unit 301, Priya)
        Parcel p9 = seedParcelIfNotExists(society, unit301, residentPriya, "ND-PO-5531", "Swiggy Instamart", "Theobroma Patisserie",
                "Artisan Pastry Box & Macarons", DeliveryRestriction.STANDARD, ParcelStatus.READY_FOR_PICKUP, "RACK-B1",
                today, LocalDateTime.now().minusHours(2), null);
        seedHistoryIfNotExists(society, p9, ParcelStatus.EXPECTED, ParcelStatus.READY_FOR_PICKUP, receptionStaff, UserRole.RECEPTION,
                "Perishable tagged item stored in refrigerated compartment RACK-B1.");

        // PARCEL 10: Scheduled Delivery (Unit 402, Dr. Arvind)
        Parcel p10 = seedParcelIfNotExists(society, unit402, residentArvind, "ND-PO-4441", "MedPlus Logistics", "Abbott Laboratories",
                "Continuous Glucose Monitoring Sensors", DeliveryRestriction.STANDARD, ParcelStatus.SCHEDULED_FOR_DELIVERY, "RACK-C1",
                today.minusDays(1), LocalDateTime.now().minusHours(7), null);
        seedHistoryIfNotExists(society, p10, ParcelStatus.EXPECTED, ParcelStatus.SCHEDULED_FOR_DELIVERY, residentArvind, UserRole.RESIDENT,
                "High-priority medical parcel scheduled for doorstep run.");

        // 7. Seed Active & Completed Runner Delivery Assignments for Ramesh Kumar
        seedRunnerDeliveryWorkflow(society, unit201, residentRohan, runnerRamesh, receptionStaff, p7, todaySlotEvening, AssignmentStatus.ACCEPTED);
        seedRunnerDeliveryWorkflow(society, unit304, residentVikram, runnerRamesh, receptionStaff, p2, todaySlotEvening, AssignmentStatus.ASSIGNED);

        log.info("Comprehensive presentation-ready demonstration dataset successfully initialized for Prestige Oasis.");
    }

    private ApartmentUnit seedUnitIfNotExists(Society society, Building building, String unitNumber, int floor) {
        return unitRepository.findByBuildingIdAndUnitNumber(building.getId(), unitNumber)
                .orElseGet(() -> unitRepository.save(new ApartmentUnit(society, building, unitNumber, floor)));
    }

    private User seedUserIfNotExists(Society society, ApartmentUnit unit, String phone, String email,
                                     String rawPassword, String fullName, UserRole role) {
        return userRepository.findBySocietyIdAndPhoneNumber(society.getId(), phone)
                .orElseGet(() -> {
                    User user = new User(society, unit, phone, email, passwordEncoder.encode(rawPassword), fullName, role);
                    User saved = userRepository.save(user);
                    log.info("Created demo user [{}] with role {}", phone, role);
                    return saved;
                });
    }

    private Parcel seedParcelIfNotExists(Society society, ApartmentUnit unit, User resident, String tracking,
                                         String courier, String vendor, String desc, DeliveryRestriction restriction,
                                         ParcelStatus status, String location, LocalDate expectedDate,
                                         LocalDateTime receivedAt, LocalDateTime deliveredAt) {
        List<Parcel> existing = parcelRepository.findBySocietyIdAndTrackingNumber(society.getId(), tracking);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }

        Parcel parcel = new Parcel(society, unit, resident, tracking, courier);
        parcel.setVendorName(vendor);
        parcel.setItemDescription(desc);
        parcel.setDeliveryRestriction(restriction);
        parcel.setStatus(status);
        parcel.setHoldingLocation(location);
        parcel.setExpectedDate(expectedDate);
        parcel.setReceivedAt(receivedAt);
        parcel.setDeliveredAt(deliveredAt);

        Parcel saved = parcelRepository.save(parcel);
        log.info("Seeded demo parcel [{}] with status {} for Unit {}", tracking, status, unit.getUnitNumber());
        return saved;
    }

    private void seedHistoryIfNotExists(Society society, Parcel parcel, ParcelStatus from, ParcelStatus to,
                                        User actor, UserRole role, String description) {
        List<ParcelHistory> history = parcelHistoryRepository.findBySocietyIdAndParcelIdOrderByCreatedAtAsc(society.getId(), parcel.getId());
        boolean alreadyExists = history.stream().anyMatch(h -> h.getFromStatus() == from && h.getToStatus() == to);
        if (!alreadyExists) {
            ParcelHistory record = new ParcelHistory(society, parcel, from, to, actor, role, description);
            parcelHistoryRepository.save(record);
        }
    }

    private void seedRunnerDeliveryWorkflow(Society society, ApartmentUnit unit, User resident, User runner,
                                           User staff, Parcel parcel, DeliverySlot slot, AssignmentStatus status) {
        String idempotencyKeyHash = "demo_booking_hash_" + parcel.getId();
        String payloadHash = "demo_payload_hash_" + parcel.getId();

        DeliveryBooking booking = bookingRepository
                .findBySocietyIdAndResidentIdAndIdempotencyKeyHash(society.getId(), resident.getId(), idempotencyKeyHash)
                .orElseGet(() -> {
                    DeliveryBooking b = new DeliveryBooking(society, slot, unit, resident,
                            BookingType.DOORSTEP_DELIVERY, idempotencyKeyHash, payloadHash);
                    b.setStatus(status == AssignmentStatus.COMPLETED ? BookingStatus.COMPLETED :
                            (status == AssignmentStatus.ACCEPTED ? BookingStatus.DISPATCHED : BookingStatus.CONFIRMED));
                    b.setDeliveryNotes("Please deliver to doorstep. Buzzer ring once.");
                    return bookingRepository.save(b);
                });

        // Link parcel to booking
        if (bookingParcelRepository.findBySocietyIdAndBookingId(society.getId(), booking.getId()).isEmpty()) {
            BookingParcel bp = new BookingParcel(booking, parcel, society, unit);
            if (status == AssignmentStatus.COMPLETED) {
                bp.setItemDeliveryStatus(ItemDeliveryStatus.DELIVERED);
            }
            bookingParcelRepository.save(bp);
        }

        // Link assignment to runner
        if (assignmentRepository.findBySocietyIdAndRunnerIdAndStatus(society.getId(), runner.getId(), status).isEmpty()) {
            DeliveryAssignment assignment = new DeliveryAssignment(society, booking, runner, staff);
            assignment.setStatus(status);
            if (status == AssignmentStatus.COMPLETED) {
                assignment.complete();
            }
            assignmentRepository.save(assignment);
            log.info("Seeded demo delivery assignment for runner {} on booking {}", runner.getFullName(), booking.getId());
        }
    }
}
