package com.careLink.backend.repository;

import com.careLink.backend.entity.MedicalReport;
import java.util.*;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MedicalReportRepository extends JpaRepository<MedicalReport, UUID> {
    List<MedicalReport> findAllByPatientIdOrderByReportDateDescCreatedAtDesc(Long patientId);
    Optional<MedicalReport> findByIdAndPatientId(UUID id, Long patientId);

    @Modifying
    @Query("""
            update MedicalReport r set r.processingStatus = 'FAILED', r.errorMessage = :message, r.updatedAt = :now,
                r.provider = case when r.provider = :detecting then :unknown else r.provider end
            where r.processingStatus = 'PROCESSING'
            """)
    int failUnfinished(@Param("message") String message, @Param("detecting") String detecting,
            @Param("unknown") String unknown, @Param("now") Instant now);
}
