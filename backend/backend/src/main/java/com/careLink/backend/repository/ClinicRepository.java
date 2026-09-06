package com.careLink.backend.repository;

import com.careLink.backend.entity.Clinic;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClinicRepository extends JpaRepository<Clinic, UUID> {
    boolean existsByRegistrationNumberIgnoreCase(String registrationNumber);
}
