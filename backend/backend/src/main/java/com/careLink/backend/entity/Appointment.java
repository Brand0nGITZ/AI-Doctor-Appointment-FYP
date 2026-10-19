package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "appointments")
public class Appointment {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "clinic_id") private Clinic clinic;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "clinic_patient_id") private ClinicPatient patient;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "slot_id") private AppointmentSlot slot;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "ai_consultation_id") private AiConsultation triageConsultation;
    @Column(name = "doctor_name", nullable = false, length = 150) private String doctorName;
    @Column(name = "appointment_date", nullable = false) private LocalDate date;
    @Column(name = "start_time", nullable = false) private LocalTime startTime;
    @Column(name = "end_time", nullable = false) private LocalTime endTime;
    @Column(name = "booking_source", nullable = false, length = 20) private String bookingSource;
    @Column(name = "visit_reason", nullable = false, length = 500) private String visitReason;
    @Column(name = "queue_number", nullable = false) private int queueNumber;
    @Column(nullable = false, length = 30) private String status;
    @Column(name = "arrival_time") private Instant arrivalTime;
    @Column(name = "consultation_started_at") private Instant consultationStartedAt;
    @Column(name = "consultation_completed_at") private Instant consultationCompletedAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected Appointment() {}

    public Appointment(Clinic clinic, ClinicPatient patient, AppointmentSlot slot, String doctorName, LocalDate date,
                       LocalTime startTime, LocalTime endTime, String bookingSource, String visitReason,
                       int queueNumber, Instant arrivalTime) {
        this.id = UUID.randomUUID(); this.clinic = clinic; this.patient = patient; this.slot = slot;
        this.doctorName = doctorName.trim(); this.date = date; this.startTime = startTime; this.endTime = endTime;
        this.bookingSource = bookingSource; this.visitReason = visitReason.trim(); this.queueNumber = queueNumber;
        this.status = "WAITING"; this.arrivalTime = arrivalTime; this.createdAt = Instant.now(); this.updatedAt = this.createdAt;
    }

    public void linkTriage(AiConsultation consultation) { this.triageConsultation = consultation; }
    public void complete() { this.status = "COMPLETED"; this.consultationCompletedAt = Instant.now(); this.updatedAt = Instant.now(); }
    public void cancel() { this.status = "CANCELLED"; this.updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public Clinic getClinic() { return clinic; }
    public ClinicPatient getPatient() { return patient; }
    public AppointmentSlot getSlot() { return slot; }
    public AiConsultation getTriageConsultation() { return triageConsultation; }
    public String getDoctorName() { return doctorName; }
    public LocalDate getDate() { return date; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public String getBookingSource() { return bookingSource; }
    public String getVisitReason() { return visitReason; }
    public int getQueueNumber() { return queueNumber; }
    public String getStatus() { return status; }
    public Instant getArrivalTime() { return arrivalTime; }
}
