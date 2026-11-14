package com.careLink.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "treatments")
public class Treatment {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "clinic_id", nullable = false)
    private Clinic clinic;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "doctor_staff_id") private ClinicStaff doctorStaff;
    @OneToOne(fetch = FetchType.LAZY) @JoinColumn(name = "appointment_id") private Appointment appointment;
    @Column(name = "patient_reference", nullable = false, length = 40) private String patientReference;
    @Column(name = "patient_name", nullable = false, length = 150) private String patientName;
    @Column(name = "doctor_name", nullable = false, length = 150) private String doctorName;
    @Column(name = "visit_date", nullable = false) private LocalDate visitDate;
    @Column(nullable = false, length = 300) private String diagnosis;
    @Column(name = "clinical_notes", columnDefinition = "text") private String clinicalNotes;
    @Column(name = "consultation_fee", nullable = false, precision = 10, scale = 2) private BigDecimal consultationFee;
    @Column(name = "medication_subtotal", nullable = false, precision = 10, scale = 2) private BigDecimal medicationSubtotal;
    @Column(name = "total_amount", nullable = false, precision = 10, scale = 2) private BigDecimal totalAmount;
    @Column(nullable = false, length = 20) private String status;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @OneToMany(mappedBy = "treatment", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("medicationName ASC")
    private List<TreatmentPrescription> prescriptions = new ArrayList<>();
    /** At most one row (unique in the database). A lazy, batched list avoids one extra query per loaded treatment. */
    @OneToMany(mappedBy = "treatment", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    private List<TreatmentMedicalReport> medicalReports = new ArrayList<>();

    protected Treatment() {}

    public Treatment(Clinic clinic) {
        this.id = UUID.randomUUID();
        this.clinic = clinic;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
        this.status = "COMPLETED";
    }

    public Treatment(Clinic clinic, ClinicStaff doctorStaff, Appointment appointment) {
        this(clinic);
        this.doctorStaff = doctorStaff;
        this.appointment = appointment;
    }

    public void update(String patientReference, String patientName, String doctorName, LocalDate visitDate,
                       String diagnosis, String clinicalNotes, BigDecimal consultationFee,
                       BigDecimal medicationSubtotal, List<TreatmentPrescription> items) {
        this.patientReference = patientReference;
        this.patientName = patientName;
        this.doctorName = doctorName;
        this.visitDate = visitDate;
        this.diagnosis = diagnosis;
        this.clinicalNotes = clinicalNotes;
        this.consultationFee = consultationFee;
        this.medicationSubtotal = medicationSubtotal;
        this.totalAmount = consultationFee.add(medicationSubtotal);
        this.updatedAt = Instant.now();
        prescriptions.clear();
        items.forEach(item -> { item.attachTo(this); prescriptions.add(item); });
    }

    /** Writes the visit's medical report, or rewrites it when the doctor edits it later. */
    public void writeMedicalReport(String symptoms, String diagnosis, String treatmentReasons) {
        if (medicalReports.isEmpty()) medicalReports.add(new TreatmentMedicalReport(this));
        medicalReports.get(0).write(symptoms, diagnosis, treatmentReasons);
    }

    public UUID getId() { return id; }
    public Clinic getClinic() { return clinic; }
    public ClinicStaff getDoctorStaff() { return doctorStaff; }
    public Appointment getAppointment() { return appointment; }
    public String getPatientReference() { return patientReference; }
    public String getPatientName() { return patientName; }
    public String getDoctorName() { return doctorName; }
    public LocalDate getVisitDate() { return visitDate; }
    public String getDiagnosis() { return diagnosis; }
    public String getClinicalNotes() { return clinicalNotes; }
    public BigDecimal getConsultationFee() { return consultationFee; }
    public BigDecimal getMedicationSubtotal() { return medicationSubtotal; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getStatus() { return status; }
    public List<TreatmentPrescription> getPrescriptions() { return List.copyOf(prescriptions); }
    public TreatmentMedicalReport getMedicalReport() { return medicalReports.isEmpty() ? null : medicalReports.get(0); }
}
