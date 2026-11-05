package com.careLink.backend.repository;

import com.careLink.backend.entity.MedicationDose;
import com.careLink.backend.entity.TreatmentPrescription;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MedicationDoseRepository extends JpaRepository<MedicationDose, UUID> {
    @Query("""
            select d from MedicationDose d
            join fetch d.prescription
            join fetch d.patient
            where d.remindAt <= :now and d.takenAt is null
            order by d.remindAt, d.prescription.medicationName
            """)
    List<MedicationDose> findRemindersDue(@Param("now") Instant now);

    @Query("""
            select d from MedicationDose d
            join fetch d.prescription p
            join fetch p.treatment
            where d.patient.id = :patientId and d.dueAt >= :from and d.dueAt < :to
            order by d.dueAt, p.medicationName
            """)
    List<MedicationDose> findForPatientBetween(@Param("patientId") Long patientId, @Param("from") Instant from,
                                               @Param("to") Instant to);

    Optional<MedicationDose> findFirstByPatientIdAndTakenAtIsNullAndDueAtAfterOrderByDueAtAsc(Long patientId, Instant after);

    Optional<MedicationDose> findByIdAndPatientId(UUID id, Long patientId);

    /** Prescriptions from invoices paid since the given time, to find the ones taken only when needed. */
    @Query("""
            select p from Invoice i
            join i.treatment t
            join t.prescriptions p
            where t.appointment.patient.patientRecord.id = :patientId
              and i.status = 'PAID' and i.paidAt >= :since
            order by i.paidAt desc, p.medicationName
            """)
    List<TreatmentPrescription> findPaidPrescriptionsSince(@Param("patientId") Long patientId, @Param("since") Instant since);
}
