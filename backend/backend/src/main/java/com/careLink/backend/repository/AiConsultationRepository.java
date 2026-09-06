package com.careLink.backend.repository;

import com.careLink.backend.entity.AiConsultation;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiConsultationRepository extends JpaRepository<AiConsultation, Long> {
    Optional<AiConsultation> findByIdAndPatientAppUserFirebaseUid(Long id, String firebaseUid);

    List<AiConsultation> findByPatientAppUserFirebaseUidOrderByStartedAtDesc(String firebaseUid);
}
