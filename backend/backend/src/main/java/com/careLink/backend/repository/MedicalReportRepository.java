package com.careLink.backend.repository;

import com.careLink.backend.entity.MedicalReport;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicalReportRepository extends JpaRepository<MedicalReport, UUID> {
    List<MedicalReport> findAllByPatientIdOrderByReportDateDescCreatedAtDesc(Long patientId);
    Optional<MedicalReport> findByIdAndPatientId(UUID id, Long patientId);
}
