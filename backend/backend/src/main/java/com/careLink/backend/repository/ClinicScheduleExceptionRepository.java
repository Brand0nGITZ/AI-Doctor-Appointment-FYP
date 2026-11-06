package com.careLink.backend.repository;

import com.careLink.backend.entity.ClinicScheduleException;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClinicScheduleExceptionRepository extends JpaRepository<ClinicScheduleException, UUID> {
    Optional<ClinicScheduleException> findByClinicIdAndDate(UUID clinicId, LocalDate date);
    List<ClinicScheduleException> findByClinicIdAndDateBetweenOrderByDateAsc(UUID clinicId, LocalDate from, LocalDate to);
    List<ClinicScheduleException> findByClinicIdInAndDateBetween(Collection<UUID> clinicIds, LocalDate from, LocalDate to);
}
