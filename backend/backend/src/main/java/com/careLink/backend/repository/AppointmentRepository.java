package com.careLink.backend.repository;

import com.careLink.backend.entity.Appointment;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {
    List<Appointment> findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(UUID clinicId, LocalDate from, LocalDate to);
    Optional<Appointment> findByIdAndClinicId(UUID id, UUID clinicId);
    Optional<Appointment> findByIdAndClinicIdAndDoctorStaffId(UUID id, UUID clinicId, UUID doctorStaffId);
    @Query("select a from Appointment a where a.id = :appointmentId and a.patient.patientRecord.appUser.firebaseUid = :firebaseUid")
    Optional<Appointment> findPatientAppointment(@Param("appointmentId") UUID appointmentId,
                                                 @Param("firebaseUid") String firebaseUid);
    List<Appointment> findByPatientPatientRecordAppUserFirebaseUidOrderByCreatedAtDesc(String firebaseUid);
    List<Appointment> findByClinicIdAndDoctorStaffIdAndDateAndStatusInOrderByStartTimeAsc(UUID clinicId, UUID doctorStaffId,
                                                                                         LocalDate date, Collection<String> statuses);

    /**
     * Online bookings whose slot has ended with no attendance check-in. Walk-ins are excluded because they
     * arrive in person and never check in, and unapproved requests because they never received a QR.
     */
    @Modifying
    @Query("""
            update Appointment a set a.status = 'NO_SHOW', a.updatedAt = :now
            where a.status = 'WAITING' and a.bookingSource = 'ONLINE' and a.attendanceCheckedInAt is null
              and (a.date < :today or (a.date = :today and a.endTime < :time))
            """)
    int markMissedAsNoShow(@Param("today") LocalDate today, @Param("time") LocalTime time, @Param("now") Instant now);

    /** Upcoming online bookings that belong to a patient app account, for the reminder scheduler. */
    @Query("""
            select a from Appointment a
            join fetch a.clinic
            join fetch a.patient p
            join fetch p.patientRecord r
            join fetch r.appUser
            where a.status = 'WAITING' and a.bookingSource = 'ONLINE' and a.date between :from and :to
            """)
    List<Appointment> findUpcomingOnlineWithPatientAccount(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select coalesce(max(a.queueNumber), 0) from Appointment a where a.clinic.id = :clinicId and a.date = :date")
    int maxQueueNumber(@Param("clinicId") UUID clinicId, @Param("date") LocalDate date);

    @Query("""
            select count(a) > 0 from Appointment a
            where a.clinic.id = :clinicId and a.date = :date and lower(a.doctorName) = lower(:doctorName)
              and a.status not in ('CANCELLED', 'REJECTED') and a.startTime < :endTime and a.endTime > :startTime
            """)
    boolean hasDoctorOverlap(@Param("clinicId") UUID clinicId, @Param("date") LocalDate date,
                             @Param("doctorName") String doctorName, @Param("startTime") LocalTime startTime,
                             @Param("endTime") LocalTime endTime);

    @Query("""
            select count(a) > 0 from Appointment a
            where a.clinic.id = :clinicId and a.patient.id = :patientId and a.date = :date
              and a.status not in ('CANCELLED', 'REJECTED') and a.startTime < :endTime and a.endTime > :startTime
            """)
    boolean hasPatientOverlap(@Param("clinicId") UUID clinicId, @Param("patientId") UUID patientId,
                              @Param("date") LocalDate date, @Param("startTime") LocalTime startTime,
                              @Param("endTime") LocalTime endTime);

    @Query("""
            select count(a) > 0 from Appointment a
            where a.patient.patientRecord.id = :patientRecordId and a.date = :date
              and a.status not in ('CANCELLED', 'REJECTED') and a.startTime < :endTime and a.endTime > :startTime
            """)
    boolean hasPatientRecordOverlap(@Param("patientRecordId") Long patientRecordId,
                                    @Param("date") LocalDate date, @Param("startTime") LocalTime startTime,
                                    @Param("endTime") LocalTime endTime);

    /** The same check when moving a booking, ignoring the booking being moved. */
    @Query("""
            select count(a) > 0 from Appointment a
            where a.patient.patientRecord.id = :patientRecordId and a.id <> :appointmentId and a.date = :date
              and a.status not in ('CANCELLED', 'REJECTED') and a.startTime < :endTime and a.endTime > :startTime
            """)
    boolean hasOtherPatientRecordOverlap(@Param("patientRecordId") Long patientRecordId,
                                         @Param("appointmentId") UUID appointmentId,
                                         @Param("date") LocalDate date, @Param("startTime") LocalTime startTime,
                                         @Param("endTime") LocalTime endTime);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select a from Appointment a
            where a.id = :appointmentId
              and a.patient.patientRecord.appUser.firebaseUid = :firebaseUid
            """)
    Optional<Appointment> findPatientAppointmentForUpdate(@Param("appointmentId") UUID appointmentId,
                                                           @Param("firebaseUid") String firebaseUid);

    /** Finds appointments by the patient-facing reference, which is the first eight characters of the id. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Appointment a where a.clinic.id = :clinicId and lower(cast(a.id as string)) like :idPrefix")
    List<Appointment> findByClinicIdAndIdPrefixForUpdate(@Param("clinicId") UUID clinicId, @Param("idPrefix") String idPrefix);

    /** Locks the row so simultaneous QR scans of one appointment check in only once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Appointment a where a.id = :appointmentId and a.clinic.id = :clinicId")
    Optional<Appointment> findByIdAndClinicIdForUpdate(@Param("appointmentId") UUID appointmentId,
                                                       @Param("clinicId") UUID clinicId);

    Optional<Appointment> findFirstByTriageConsultationIdAndStatusNotIn(Long consultationId, Collection<String> statuses);

    /** Visits still taking a doctor's time on these days: not cancelled, rejected or finished. Walk-ins may have no slot. */
    @Query("""
            select a from Appointment a
            where a.clinic.id = :clinicId and a.date between :from and :to
              and a.status not in ('CANCELLED', 'REJECTED', 'COMPLETED')
            """)
    List<Appointment> findOccupyingBetween(@Param("clinicId") UUID clinicId, @Param("from") LocalDate from,
                                           @Param("to") LocalDate to);
}
