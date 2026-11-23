package com.nexdrop.domain.parcel.repository;

import com.nexdrop.domain.parcel.model.ParcelHistory;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/**
 * Spring Data repository for ParcelHistory append-only audit trail entities.
 * Restricts mutation operations by extending Repository instead of JpaRepository,
 * allowing only entity creation (save) and read queries, suppressing delete operations.
 */
public interface ParcelHistoryRepository extends Repository<ParcelHistory, Long> {

    ParcelHistory save(ParcelHistory parcelHistory);

    Optional<ParcelHistory> findById(Long id);

    List<ParcelHistory> findBySocietyIdAndParcelIdOrderByCreatedAtAsc(Long societyId, Long parcelId);

    List<ParcelHistory> findBySocietyIdAndActorId(Long societyId, Long actorId);
}
