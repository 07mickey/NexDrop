package com.nexdrop.domain.delegation.repository;

import com.nexdrop.domain.delegation.model.OtpAccessLog;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data repository for OtpAccessLog immutable audit trail entities.
 * Extends base Repository marker interface to suppress delete operations at compile time,
 * preserving audit log immutability.
 */
public interface OtpAccessLogRepository extends Repository<OtpAccessLog, Long> {

    OtpAccessLog save(OtpAccessLog log);

    Optional<OtpAccessLog> findById(Long id);

    List<OtpAccessLog> findBySocietyIdAndDelegationIdOrderByAccessedAtDesc(Long societyId, Long delegationId);

    List<OtpAccessLog> findBySocietyIdAndParcelIdOrderByAccessedAtDesc(Long societyId, Long parcelId);

    List<OtpAccessLog> findBySocietyIdAndStaffIdOrderByAccessedAtDesc(Long societyId, Long staffId);

    Optional<OtpAccessLog> findBySocietyIdAndDelegationIdAndIdempotencyKeyHashAndStaffId(
            Long societyId, Long delegationId, String idempotencyKeyHash, Long staffId);
}

