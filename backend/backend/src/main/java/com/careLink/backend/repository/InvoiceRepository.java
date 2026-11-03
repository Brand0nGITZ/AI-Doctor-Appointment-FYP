package com.careLink.backend.repository;

import com.careLink.backend.entity.Invoice;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.treatment.id = :treatmentId")
    Optional<Invoice> findByTreatmentIdForUpdate(@Param("treatmentId") UUID treatmentId);

    @Query("""
            select i from Invoice i
            where i.treatment.appointment.patient.patientRecord.appUser.firebaseUid = :firebaseUid
            order by i.createdAt desc
            """)
    List<Invoice> findPatientInvoices(@Param("firebaseUid") String firebaseUid);

    @Query("""
            select i from Invoice i
            where i.id = :invoiceId
              and i.treatment.appointment.patient.patientRecord.appUser.firebaseUid = :firebaseUid
            """)
    Optional<Invoice> findPatientInvoice(@Param("invoiceId") UUID invoiceId, @Param("firebaseUid") String firebaseUid);

    List<Invoice> findByClinicIdOrderByCreatedAtDesc(UUID clinicId);

    @Query("select i from Invoice i where i.clinic.id = :clinicId and i.treatment.visitDate between :from and :to")
    List<Invoice> findClinicInvoicesForVisits(@Param("clinicId") UUID clinicId,
                                              @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Locks the row so a counter payment and a Stripe confirmation cannot both mark the invoice paid. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id and i.clinic.id = :clinicId")
    Optional<Invoice> findByIdAndClinicIdForUpdate(@Param("id") UUID id, @Param("clinicId") UUID clinicId);
}
