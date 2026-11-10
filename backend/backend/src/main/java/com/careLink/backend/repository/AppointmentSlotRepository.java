package com.careLink.backend.repository;

import com.careLink.backend.entity.AppointmentSlot;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppointmentSlotRepository extends JpaRepository<AppointmentSlot, UUID> {
    List<AppointmentSlot> findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(UUID clinicId, LocalDate from, LocalDate to);
    List<AppointmentSlot> findByClinicIdAndDoctorStaffIdAndDateBetweenOrderByDateAscStartTimeAsc(UUID clinicId, UUID doctorStaffId, LocalDate from, LocalDate to);

    Optional<AppointmentSlot> findByIdAndClinicId(UUID id, UUID clinicId);

    /** Slots from a date onwards, for checking new weekly hours against what is already scheduled. */
    List<AppointmentSlot> findByClinicIdAndDateGreaterThanEqual(UUID clinicId, LocalDate from);

    @Query("""
            select s from AppointmentSlot s join fetch s.clinic c
            where c.active = true and c.verificationStatus = com.careLink.backend.entity.VerificationStatus.VERIFIED
              and s.available = true and s.bookedCount < s.capacity and s.date between :from and :to
              and (s.date > :today or s.startTime > :now)
            order by s.date asc, s.startTime asc
            """)
    List<AppointmentSlot> findAvailableForPatients(@Param("from") LocalDate from, @Param("to") LocalDate to,
                                                    @Param("today") LocalDate today, @Param("now") LocalTime now);

    @Query("""
            select s from AppointmentSlot s join fetch s.clinic c
            where s.doctorStaff.id = :doctorId and c.active = true
              and c.verificationStatus = com.careLink.backend.entity.VerificationStatus.VERIFIED
              and s.available = true and s.bookedCount < s.capacity and s.date between :from and :to
              and (s.date > :today or s.startTime > :now)
            order by s.date asc, s.startTime asc
            """)
    List<AppointmentSlot> findAvailableForPatientDoctor(@Param("doctorId") UUID doctorId,
                                                         @Param("from") LocalDate from, @Param("to") LocalDate to,
                                                         @Param("today") LocalDate today, @Param("now") LocalTime now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AppointmentSlot s join fetch s.clinic where s.id = :id")
    Optional<AppointmentSlot> findByIdForBooking(@Param("id") UUID id);

    @Query("""
            select count(s) > 0 from AppointmentSlot s
            where s.clinic.id = :clinicId and s.date = :date and lower(s.doctorName) = lower(:doctorName)
              and s.id <> :excludedId and s.startTime < :endTime and s.endTime > :startTime
            """)
    boolean hasOverlap(@Param("clinicId") UUID clinicId, @Param("date") LocalDate date,
                       @Param("doctorName") String doctorName, @Param("startTime") LocalTime startTime,
                       @Param("endTime") LocalTime endTime, @Param("excludedId") UUID excludedId);
}
