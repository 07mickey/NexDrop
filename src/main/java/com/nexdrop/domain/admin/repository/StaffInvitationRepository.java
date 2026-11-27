package com.nexdrop.domain.admin.repository;

import com.nexdrop.domain.admin.model.InvitationStatus;
import com.nexdrop.domain.admin.model.InvitationType;
import com.nexdrop.domain.admin.model.StaffInvitation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StaffInvitationRepository extends JpaRepository<StaffInvitation, Long> {

    Optional<StaffInvitation> findByTokenHash(String tokenHash);

    List<StaffInvitation> findBySocietyIdOrderByCreatedAtDesc(Long societyId);

    List<StaffInvitation> findBySocietyIdAndStatus(Long societyId, InvitationStatus status);

    Optional<StaffInvitation> findByUserIdAndStatus(Long userId, InvitationStatus status);

    List<StaffInvitation> findByUserIdAndStatusOrderByCreatedAtDesc(Long userId, InvitationStatus status);

    Optional<StaffInvitation> findByStaffLoginIdAndInvitationTypeAndStatus(String staffLoginId, InvitationType type,
            InvitationStatus status);

    List<StaffInvitation> findByStaffLoginIdAndStatus(String staffLoginId, InvitationStatus status);

    List<StaffInvitation> findByUserId(Long userId);

    List<StaffInvitation> findByUserIdOrderByCreatedAtDesc(Long userId);
}
