package com.nexdrop.domain.support.repository;

import com.nexdrop.domain.support.model.SupportIssue;
import com.nexdrop.domain.support.model.SupportIssuePriority;
import com.nexdrop.domain.support.model.SupportIssueStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface SupportIssueRepository extends JpaRepository<SupportIssue, Long> {

    Optional<SupportIssue> findByReferenceNumber(String referenceNumber);

    Optional<SupportIssue> findByIdAndSocietyId(Long id, Long societyId);

    List<SupportIssue> findBySocietyIdOrderByCreatedAtDesc(Long societyId);

    List<SupportIssue> findAllByOrderByCreatedAtDesc();

    long countByStatus(SupportIssueStatus status);

    long countByStatusIn(Collection<SupportIssueStatus> statuses);

    long countByPriorityAndStatusIn(SupportIssuePriority priority, Collection<SupportIssueStatus> statuses);

    long countBySocietyId(Long societyId);

    long countBySocietyIdAndStatus(Long societyId, SupportIssueStatus status);

    long countBySocietyIdAndStatusIn(Long societyId, Collection<SupportIssueStatus> statuses);

    @Query("SELECT s FROM SupportIssue s WHERE " +
           "(:societyId IS NULL OR s.society.id = :societyId) AND " +
           "(:status IS NULL OR s.status = :status) AND " +
           "(:priority IS NULL OR s.priority = :priority) " +
           "ORDER BY s.createdAt DESC")
    List<SupportIssue> findFiltered(
            @Param("societyId") Long societyId,
            @Param("status") SupportIssueStatus status,
            @Param("priority") SupportIssuePriority priority
    );
}
