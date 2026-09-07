package com.careLink.backend.repository;

import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.VerificationStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClinicRepository extends JpaRepository<Clinic, UUID> {
    boolean existsByRegistrationNumberIgnoreCase(String registrationNumber);
    List<Clinic> findAllByOrderByCreatedAtDesc();
    List<Clinic> findByVerificationStatusOrderByCreatedAtDesc(VerificationStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Clinic c where c.id = :clinicId")
    Optional<Clinic> findByIdForReview(@Param("clinicId") UUID clinicId);
}
