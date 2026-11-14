package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** The formal report the treating doctor writes for one visit; the visit's insurance claim needs it (IMP-24). */
@Entity
@Table(name = "treatment_medical_reports")
public class TreatmentMedicalReport {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "treatment_id", nullable = false, unique = true)
    private Treatment treatment;
    @Column(nullable = false, columnDefinition = "text") private String symptoms;
    @Column(nullable = false, length = 300) private String diagnosis;
    @Column(name = "treatment_reasons", nullable = false, columnDefinition = "text") private String treatmentReasons;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected TreatmentMedicalReport() {}

    TreatmentMedicalReport(Treatment treatment) {
        id = UUID.randomUUID();
        this.treatment = treatment;
        createdAt = Instant.now();
    }

    void write(String symptoms, String diagnosis, String treatmentReasons) {
        this.symptoms = symptoms;
        this.diagnosis = diagnosis;
        this.treatmentReasons = treatmentReasons;
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getSymptoms() { return symptoms; }
    public String getDiagnosis() { return diagnosis; }
    public String getTreatmentReasons() { return treatmentReasons; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
