package com.careLink.backend.repository;

import com.careLink.backend.entity.PatientDevice;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientDeviceRepository extends JpaRepository<PatientDevice, UUID> {
    Optional<PatientDevice> findByFcmToken(String fcmToken);
    List<PatientDevice> findByPatientId(Long patientId);
    void deleteByFcmTokenAndPatientId(String fcmToken, Long patientId);
}
