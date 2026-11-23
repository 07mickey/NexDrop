package com.nexdrop.domain.delivery.service;

import com.nexdrop.domain.delivery.dto.BookingCreationCommand;
import com.nexdrop.domain.delivery.exception.DuplicateActiveParcelBookingException;
import com.nexdrop.domain.delivery.exception.InvalidBookingConfigurationException;
import com.nexdrop.domain.delivery.exception.SlotCapacityExceededException;
import com.nexdrop.domain.delivery.model.BookingParcel;
import com.nexdrop.domain.delivery.model.BookingType;
import com.nexdrop.domain.delivery.model.DeliveryBooking;
import com.nexdrop.domain.delivery.model.DeliverySlot;
import com.nexdrop.domain.delivery.repository.BookingParcelRepository;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.ArrayList;
import java.util.List;

/**
 * Isolated execution boundary for delivery booking creation (C6 Step 1).
 * Executes in a REQUIRES_NEW transaction so that any integrity violation (e.g. duplicate idempotency key)
 * causes a clean rollback of this transaction, safely reverting speculative capacity updates.
 */
@Service
public class BookingExecutionService {

    private final SocietyRepository societyRepository;
    private final UserRepository userRepository;
    private final ApartmentUnitRepository apartmentUnitRepository;
    private final ParcelRepository parcelRepository;
    private final DeliverySlotRepository deliverySlotRepository;
    private final DeliveryBookingRepository deliveryBookingRepository;
    private final BookingParcelRepository bookingParcelRepository;

    public BookingExecutionService(
            SocietyRepository societyRepository,
            UserRepository userRepository,
            ApartmentUnitRepository apartmentUnitRepository,
            ParcelRepository parcelRepository,
            DeliverySlotRepository deliverySlotRepository,
            DeliveryBookingRepository deliveryBookingRepository,
            BookingParcelRepository bookingParcelRepository) {
        this.societyRepository = societyRepository;
        this.userRepository = userRepository;
        this.apartmentUnitRepository = apartmentUnitRepository;
        this.parcelRepository = parcelRepository;
        this.deliverySlotRepository = deliverySlotRepository;
        this.deliveryBookingRepository = deliveryBookingRepository;
        this.bookingParcelRepository = bookingParcelRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public DeliveryBooking attemptBookingCreation(BookingCreationCommand command) {
        // 1. Verify tenant & user boundaries
        Society society = societyRepository.findById(command.societyId())
                .orElseThrow(() -> new InvalidBookingConfigurationException("Society not found: " + command.societyId()));

        User resident = userRepository.findById(command.residentId())
                .orElseThrow(() -> new InvalidBookingConfigurationException("Resident not found: " + command.residentId()));
        if (!resident.getSociety().getId().equals(society.getId())) {
            throw new InvalidBookingConfigurationException("Resident does not belong to society: " + society.getId());
        }

        ApartmentUnit unit = apartmentUnitRepository.findById(command.unitId())
                .orElseThrow(() -> new InvalidBookingConfigurationException("Apartment unit not found: " + command.unitId()));
        if (!unit.getSociety().getId().equals(society.getId())) {
            throw new InvalidBookingConfigurationException("Unit does not belong to society: " + society.getId());
        }

        // 2. Validate booking type & delivery slot invariant (C5)
        DeliverySlot slot = null;
        if (command.bookingType() == BookingType.DOORSTEP_DELIVERY) {
            if (command.slotId() == null) {
                throw new InvalidBookingConfigurationException("DOORSTEP_DELIVERY requires a non-null slotId (chk_booking_type_slot)");
            }
            slot = deliverySlotRepository.findByIdAndSocietyId(command.slotId(), command.societyId())
                    .orElseThrow(() -> new InvalidBookingConfigurationException("Delivery slot not found: " + command.slotId()));

            // Concurrency-safe atomic capacity increment
            int rowsUpdated = deliverySlotRepository.incrementBookedCountIfUnderCapacity(slot.getId(), society.getId());
            if (rowsUpdated == 0) {
                throw new SlotCapacityExceededException("Slot capacity exceeded or slot inactive for slot ID: " + slot.getId());
            }
        } else if (command.bookingType() == BookingType.SELF_PICKUP) {
            if (command.slotId() != null) {
                throw new InvalidBookingConfigurationException("SELF_PICKUP requires slotId to be null (chk_booking_type_slot)");
            }
        }

        // 3. Validate parcels existence and C7 flat match
        List<Parcel> parcels = new ArrayList<>();
        for (Long parcelId : command.parcelIds()) {
            Parcel parcel = parcelRepository.findByIdAndSocietyId(parcelId, command.societyId())
                    .orElseThrow(() -> new InvalidBookingConfigurationException("Parcel not found or outside society: " + parcelId));

            if (!parcel.getUnit().getId().equals(unit.getId())) {
                throw new InvalidBookingConfigurationException("Parcel " + parcelId + " belongs to unit "
                        + parcel.getUnit().getId() + " but booking is for unit " + unit.getId() + " (C7 flat match violation)");
            }

            if (command.bookingType() == BookingType.DOORSTEP_DELIVERY
                    && parcel.getDeliveryRestriction() != com.nexdrop.domain.parcel.model.DeliveryRestriction.STANDARD) {
                throw new InvalidBookingConfigurationException("Parcel " + parcelId + " has restriction "
                        + parcel.getDeliveryRestriction() + " and is not eligible for doorstep delivery");
            }

            parcels.add(parcel);
        }

        // 4. Persist delivery booking (C5 Idempotency Key & Slot Independence)
        // Saved and flushed FIRST so duplicate idempotency keys fail immediately on uk_booking_resident_idempotency
        DeliveryBooking booking = new DeliveryBooking(
                society,
                slot,
                unit,
                resident,
                command.bookingType(),
                command.idempotencyKeyHash(),
                command.requestPayloadHash()
        );
        booking.setDeliveryNotes(command.deliveryNotes());
        DeliveryBooking savedBooking = deliveryBookingRepository.saveAndFlush(booking);

        // 5. Bundle parcels into booking_parcels (C7 Single Active Invariant)
        for (Parcel parcel : parcels) {
            if (bookingParcelRepository.findByActiveParcelId(parcel.getId()).isPresent()) {
                throw new DuplicateActiveParcelBookingException("Parcel " + parcel.getId() + " is already active in another booking (C7 invariant)");
            }
            BookingParcel bookingParcel = new BookingParcel(savedBooking, parcel, society, unit);
            bookingParcelRepository.save(bookingParcel);
        }
        bookingParcelRepository.flush();

        return savedBooking;
    }
}
