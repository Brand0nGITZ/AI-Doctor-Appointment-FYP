package com.careLink.backend.repository;

import com.careLink.backend.entity.Treatment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TreatmentRepository extends JpaRepository<Treatment, UUID> {
    @EntityGraph(attributePaths = "prescriptions")
    List<Treatment> findByClinicIdOrderByVisitDateDescCreatedAtDesc(UUID clinicId);

    List<Treatment> findByClinicIdAndVisitDateBetween(UUID clinicId, LocalDate from, LocalDate to);

    @EntityGraph(attributePaths = "prescriptions")
    Optional<Treatment> findByIdAndClinicId(UUID id, UUID clinicId);
    @EntityGraph(attributePaths = "prescriptions")
    List<Treatment> findByClinicIdAndDoctorStaffIdOrderByVisitDateDescCreatedAtDesc(UUID clinicId, UUID doctorStaffId);
    @EntityGraph(attributePaths = "prescriptions")
    Optional<Treatment> findByIdAndClinicIdAndDoctorStaffId(UUID id, UUID clinicId, UUID doctorStaffId);
    boolean existsByAppointmentId(UUID appointmentId);
}
