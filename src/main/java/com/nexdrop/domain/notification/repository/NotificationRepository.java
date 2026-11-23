package com.nexdrop.domain.notification.repository;

import com.nexdrop.domain.notification.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findBySocietyIdAndUserIdOrderByCreatedAtDesc(Long societyId, Long userId);

    Optional<Notification> findByIdAndSocietyIdAndUserId(Long id, Long societyId, Long userId);

    long countBySocietyIdAndUserIdAndIsReadFalse(Long societyId, Long userId);

    List<Notification> findBySocietyIdAndUserIdAndIdGreaterThanOrderByIdAsc(Long societyId, Long userId, Long lastEventId);

    @Modifying
    @Query("UPDATE Notification n SET n.isRead = true WHERE n.society.id = :societyId AND n.user.id = :userId AND n.isRead = false")
    int markAllAsReadBySocietyIdAndUserId(@Param("societyId") Long societyId, @Param("userId") Long userId);
}
