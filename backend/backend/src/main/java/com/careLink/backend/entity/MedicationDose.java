package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** One scheduled dose. A dose becomes missed once it has gone untaken for {@link #MISSED_AFTER}. */
@Entity
@Table(name = "medication_doses")
public class MedicationDose {
    public static final Duration MISSED_AFTER = Duration.ofHours(4);
    public static final String UPCOMING = "UPCOMING";
    public static final String DUE = "DUE";
    public static final String TAKEN = "TAKEN";
    public static final String MISSED = "MISSED";

    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prescription_id", nullable = false)
    private TreatmentPrescription prescription;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private PatientRecord patient;
    @Column(name = "dose_number", nullable = false) private int doseNumber;
    @Column(name = "due_at", nullable = false) private Instant dueAt;
    @Column(name = "remind_at") private Instant remindAt;
    @Column(name = "taken_at") private Instant takenAt;
    @Column(name = "delivery_status", length = 20) private String deliveryStatus;
    @Column(name = "delivery_detail", length = 300) private String deliveryDetail;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    protected MedicationDose() {}

    public MedicationDose(TreatmentPrescription prescription, PatientRecord patient, int doseNumber, Instant dueAt) {
        this.id = UUID.randomUUID();
        this.prescription = prescription;
        this.patient = patient;
        this.doseNumber = doseNumber;
        this.dueAt = dueAt;
        this.remindAt = dueAt;
        this.createdAt = Instant.now();
    }

    public String statusAt(Instant now) {
        if (takenAt != null) return TAKEN;
        if (now.isBefore(dueAt)) return UPCOMING;
        return now.isBefore(dueAt.plus(MISSED_AFTER)) ? DUE : MISSED;
    }

    public void markTaken(Instant at) {
        this.takenAt = at;
        this.remindAt = null;
    }

    public void snoozeUntil(Instant at) { this.remindAt = at; }

    /** Records the outcome and clears the reminder, so it is sent at most once. */
    public void recordDelivery(String status, String detail) {
        this.remindAt = null;
        this.deliveryStatus = status;
        this.deliveryDetail = detail == null || detail.length() <= 300 ? detail : detail.substring(0, 300);
    }

    public UUID getId() { return id; }
    public TreatmentPrescription getPrescription() { return prescription; }
    public PatientRecord getPatient() { return patient; }
    public int getDoseNumber() { return doseNumber; }
    public Instant getDueAt() { return dueAt; }
    public Instant getRemindAt() { return remindAt; }
    public Instant getTakenAt() { return takenAt; }
    public String getDeliveryStatus() { return deliveryStatus; }
    public String getDeliveryDetail() { return deliveryDetail; }
}
