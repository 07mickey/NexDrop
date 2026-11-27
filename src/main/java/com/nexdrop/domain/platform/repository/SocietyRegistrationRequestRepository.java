package com.nexdrop.domain.platform.repository;

import com.nexdrop.domain.platform.model.RegistrationRequestStatus;
import com.nexdrop.domain.platform.model.SocietyRegistrationRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface SocietyRegistrationRequestRepository extends JpaRepository<SocietyRegistrationRequest, Long> {

    List<SocietyRegistrationRequest> findByStatusOrderByCreatedAtDesc(RegistrationRequestStatus status);

    List<SocietyRegistrationRequest> findAllByOrderByCreatedAtDesc();

    long countByStatus(RegistrationRequestStatus status);

    boolean existsByApplicantEmailAndStatusIn(String email, Collection<RegistrationRequestStatus> statuses);

    boolean existsByApplicantPhoneAndStatusIn(String phone, Collection<RegistrationRequestStatus> statuses);

    List<SocietyRegistrationRequest> findByCreatedSocietyId(Long createdSocietyId);

    Optional<SocietyRegistrationRequest> findByApplicantEmailAndStatus(String email, RegistrationRequestStatus status);
}
