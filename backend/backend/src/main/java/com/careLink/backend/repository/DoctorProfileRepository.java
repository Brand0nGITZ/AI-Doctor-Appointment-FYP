package com.careLink.backend.repository;

import com.careLink.backend.entity.DoctorProfile;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DoctorProfileRepository extends JpaRepository<DoctorProfile, UUID> {
    Optional<DoctorProfile> findByUserId(UUID userId);
    List<DoctorProfile> findByUserIdIn(Collection<UUID> userIds);
    boolean existsByRegistrationNumberIgnoreCase(String registrationNumber);

    List<DoctorProfile> findByMmcVerificationStatus(String status);
}
