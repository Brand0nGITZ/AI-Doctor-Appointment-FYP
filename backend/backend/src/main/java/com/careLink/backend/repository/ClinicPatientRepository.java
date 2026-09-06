package com.careLink.backend.repository;

import com.careLink.backend.entity.ClinicPatient;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClinicPatientRepository extends JpaRepository<ClinicPatient, UUID> {
    Optional<ClinicPatient> findByClinicIdAndIcNumber(UUID clinicId, String icNumber);
    Optional<ClinicPatient> findByClinicIdAndReference(UUID clinicId, String reference);
}
