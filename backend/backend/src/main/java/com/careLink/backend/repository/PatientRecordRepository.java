package com.careLink.backend.repository;

import com.careLink.backend.entity.PatientRecord;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientRecordRepository extends JpaRepository<PatientRecord, Long> {
    Optional<PatientRecord> findByIcNumber(String icNumber);
    Optional<PatientRecord> findByAppUserFirebaseUid(String firebaseUid);
}
