package com.careLink.backend.repository;

import com.careLink.backend.entity.AiConsultation;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiConsultationRepository extends JpaRepository<AiConsultation, Long> {
    /** Loads the patient in the same query; triage turns read it for age and allergies. */
    @EntityGraph(attributePaths = "patient")
    Optional<AiConsultation> findByIdAndPatientAppUserFirebaseUid(Long id, String firebaseUid);

    /** Locks the session so two booking requests cannot both claim the same triage result. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from AiConsultation c
            where c.id = :id and c.patient.appUser.firebaseUid = :firebaseUid
            """)
    Optional<AiConsultation> findOwnedForUpdate(@Param("id") Long id, @Param("firebaseUid") String firebaseUid);

    List<AiConsultation> findByPatientAppUserFirebaseUidOrderByStartedAtDesc(String firebaseUid);
}
