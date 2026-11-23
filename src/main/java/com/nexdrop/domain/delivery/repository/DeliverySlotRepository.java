package com.nexdrop.domain.delivery.repository;

import com.nexdrop.domain.delivery.model.DeliverySlot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for DeliverySlot entities with concurrency-safe atomic capacity management.
 */
@Repository
public interface DeliverySlotRepository extends JpaRepository<DeliverySlot, Long> {

    Optional<DeliverySlot> findByIdAndSocietyId(Long id, Long societyId);

    List<DeliverySlot> findBySocietyIdAndSlotDateAndIsActiveTrueOrderByStartTimeAsc(Long societyId, LocalDate slotDate);

    List<DeliverySlot> findBySocietyIdAndSlotDateBetweenAndIsActiveTrue(Long societyId, LocalDate startDate, LocalDate endDate);

    boolean existsBySocietyIdAndSlotDateAndStartTimeAndEndTime(Long societyId, LocalDate slotDate, LocalTime startTime, LocalTime endTime);

    /**
     * Atomically increments booked_count only if current booked_count < capacity_limit and the slot is active.
     * Prevents oversubscription under high concurrency without table-level or distributed locks.
     *
     * @param slotId the delivery slot id
     * @param societyId the tenant society id
     * @return number of rows affected (1 if capacity reserved, 0 if capacity exhausted or inactive)
     */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE DeliverySlot s SET s.bookedCount = s.bookedCount + 1 " +
            "WHERE s.id = :slotId AND s.society.id = :societyId " +
            "AND s.bookedCount < s.capacityLimit AND s.isActive = true")
    int incrementBookedCountIfUnderCapacity(@Param("slotId") Long slotId, @Param("societyId") Long societyId);

    /**
     * Atomically decrements booked_count when a doorstep delivery booking is cancelled, ensuring count never drops below 0.
     *
     * @param slotId the delivery slot id
     * @param societyId the tenant society id
     * @return number of rows affected (1 if released, 0 if already 0 or slot not found)
     */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE DeliverySlot s SET s.bookedCount = s.bookedCount - 1 " +
            "WHERE s.id = :slotId AND s.society.id = :societyId AND s.bookedCount > 0")
    int decrementBookedCount(@Param("slotId") Long slotId, @Param("societyId") Long societyId);
}

