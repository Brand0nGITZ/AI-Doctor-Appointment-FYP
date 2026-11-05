package com.careLink.backend.repository;

import com.careLink.backend.entity.PatientRecord;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PatientRecordRepository extends JpaRepository<PatientRecord, Long> {
    Optional<PatientRecord> findByIcNumber(String icNumber);
    @EntityGraph(attributePaths = "appUser")
    Optional<PatientRecord> findByAppUserFirebaseUid(String firebaseUid);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PatientRecord p where p.id = :id")
    Optional<PatientRecord> findByIdForBooking(@Param("id") Long id);
}
