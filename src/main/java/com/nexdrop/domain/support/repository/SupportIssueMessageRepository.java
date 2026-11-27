package com.nexdrop.domain.support.repository;

import com.nexdrop.domain.support.model.SupportIssueMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SupportIssueMessageRepository extends JpaRepository<SupportIssueMessage, Long> {

    List<SupportIssueMessage> findByIssueIdOrderByCreatedAtAsc(Long issueId);

    List<SupportIssueMessage> findByIssueIdAndIsInternalNoteFalseOrderByCreatedAtAsc(Long issueId);
}
