package com.nexdrop.domain.user.repository;

import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for User accounts.
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByIdAndSocietyId(Long id, Long societyId);

    Optional<User> findBySocietyIdAndPhoneNumber(Long societyId, String phoneNumber);

    List<User> findByPhoneNumber(String phoneNumber);

    boolean existsBySocietyIdAndPhoneNumber(Long societyId, String phoneNumber);

    Optional<User> findBySocietyIdAndEmail(Long societyId, String email);

    List<User> findBySocietyIdAndRole(Long societyId, UserRole role);

    long countByRole(UserRole role);

    long countBySocietyIdAndRole(Long societyId, UserRole role);

    boolean existsBySocietyIdAndEmail(Long societyId, String email);

    @org.springframework.data.jpa.repository.Query("SELECT u FROM User u LEFT JOIN FETCH u.unit un LEFT JOIN FETCH un.building WHERE u.society.id = :societyId AND u.role = :role")
    List<User> findResidentsWithUnitAndBuilding(@org.springframework.data.repository.query.Param("societyId") Long societyId, @org.springframework.data.repository.query.Param("role") UserRole role);

    List<User> findByUnitId(Long unitId);
}

