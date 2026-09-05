package com.careLink.backend.repository;

import com.careLink.backend.entity.AppointmentSlot;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppointmentSlotRepository extends JpaRepository<AppointmentSlot, UUID> {
    List<AppointmentSlot> findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(UUID clinicId, LocalDate from, LocalDate to);

    Optional<AppointmentSlot> findByIdAndClinicId(UUID id, UUID clinicId);

    @Query("""
            select count(s) > 0 from AppointmentSlot s
            where s.clinic.id = :clinicId and s.date = :date and lower(s.doctorName) = lower(:doctorName)
              and s.id <> :excludedId and s.startTime < :endTime and s.endTime > :startTime
            """)
    boolean hasOverlap(@Param("clinicId") UUID clinicId, @Param("date") LocalDate date,
                       @Param("doctorName") String doctorName, @Param("startTime") LocalTime startTime,
                       @Param("endTime") LocalTime endTime, @Param("excludedId") UUID excludedId);
}
