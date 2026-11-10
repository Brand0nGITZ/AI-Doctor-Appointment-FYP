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
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "doctor_staff_id") private ClinicStaff doctorStaff;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "ai_consultation_id") private AiConsultation triageConsultation;
    @Column(name = "doctor_name", nullable = false, length = 150) private String doctorName;
    @Column(name = "appointment_date", nullable = false) private LocalDate date;
    @Column(name = "start_time", nullable = false) private LocalTime startTime;
    @Column(name = "end_time", nullable = false) private LocalTime endTime;
    @Column(name = "booking_source", nullable = false, length = 20) private String bookingSource;
    @Column(name = "visit_reason", nullable = false, length = 500) private String visitReason;
    @Column(name = "queue_number", nullable = false) private int queueNumber;
    @Column(nullable = false, length = 30) private String status;
    @Column(name = "review_reason", length = 500) private String reviewReason;
    @Column(name = "reviewed_at") private Instant reviewedAt;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "reviewed_by_user_id") private AppUser reviewedBy;
    @Column(name = "attendance_qr_issued_at") private Instant attendanceQrIssuedAt;
    @Column(name = "attendance_checked_in_at") private Instant attendanceCheckedInAt;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "attendance_checked_in_by_user_id") private AppUser attendanceCheckedInBy;
    @Column(name = "arrival_time") private Instant arrivalTime;
    @Column(name = "consultation_started_at") private Instant consultationStartedAt;
    @Column(name = "consultation_completed_at") private Instant consultationCompletedAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected Appointment() {}

    public Appointment(Clinic clinic, ClinicPatient patient, AppointmentSlot slot, String doctorName, LocalDate date,
                       LocalTime startTime, LocalTime endTime, String bookingSource, String visitReason,
                       int queueNumber, Instant arrivalTime) {
        this(clinic, patient, slot, slot == null ? null : slot.getDoctorStaff(), doctorName, date, startTime, endTime,
                bookingSource, visitReason, queueNumber, arrivalTime);
    }

    public Appointment(Clinic clinic, ClinicPatient patient, AppointmentSlot slot, ClinicStaff doctorStaff,
                       String doctorName, LocalDate date, LocalTime startTime, LocalTime endTime,
                       String bookingSource, String visitReason, int queueNumber, Instant arrivalTime) {
        this.id = UUID.randomUUID(); this.clinic = clinic; this.patient = patient; this.slot = slot;
        this.doctorStaff = doctorStaff;
        this.doctorName = doctorName.trim(); this.date = date; this.startTime = startTime; this.endTime = endTime;
        this.bookingSource = bookingSource; this.visitReason = visitReason.trim(); this.queueNumber = queueNumber;
        // Booking an open slot confirms it straight away; online patients get their attendance QR at once.
        this.status = "WAITING";
        this.arrivalTime = arrivalTime; this.createdAt = Instant.now(); this.updatedAt = this.createdAt;
        if ("ONLINE".equals(bookingSource)) this.attendanceQrIssuedAt = this.createdAt;
    }

    public void linkTriage(AiConsultation consultation) { this.triageConsultation = consultation; }
    /** Only requests made before instant booking still need approval; approving a confirmed booking changes nothing. */
    public void approve(AppUser reviewer) {
        if ("WAITING".equals(status) && attendanceQrIssuedAt != null) return;
        requireStatus("PENDING_REVIEW"); this.status = "WAITING"; reviewedBy = reviewer; reviewedAt = Instant.now();
        attendanceQrIssuedAt = reviewedAt; updatedAt = reviewedAt;
    }
    public void reject(AppUser reviewer, String reason) {
        requireStatus("PENDING_REVIEW"); this.status = "REJECTED"; reviewReason = clean(reason); reviewedBy = reviewer; reviewedAt = Instant.now(); updatedAt = reviewedAt;
    }
    public void startConsultation() {
        requireStatus("WAITING"); this.status = "IN_CONSULTATION"; consultationStartedAt = Instant.now(); updatedAt = consultationStartedAt;
    }
    /** The new time is confirmed at once. A fresh attendance QR is issued, so the QR for the old time stops working. */
    public void moveTo(AppointmentSlot newSlot, int newQueueNumber) {
        slot = newSlot; doctorStaff = newSlot.getDoctorStaff(); doctorName = newSlot.getDoctorName();
        date = newSlot.getDate(); startTime = newSlot.getStartTime(); endTime = newSlot.getEndTime();
        queueNumber = newQueueNumber; status = "WAITING"; reviewReason = null; reviewedAt = null;
        reviewedBy = null; updatedAt = Instant.now(); attendanceQrIssuedAt = updatedAt;
    }
    public void complete() { this.status = "COMPLETED"; this.consultationCompletedAt = Instant.now(); this.updatedAt = Instant.now(); }
    public void cancel() { this.status = "CANCELLED"; this.updatedAt = Instant.now(); }
    public void cancel(AppUser reviewer, String reason) {
        if (!"PENDING_REVIEW".equals(status) && !"WAITING".equals(status)) throw new IllegalStateException("This appointment can no longer be cancelled.");
        this.status = "CANCELLED"; reviewReason = clean(reason); reviewedBy = reviewer; reviewedAt = Instant.now(); updatedAt = reviewedAt;
    }
    public UUID getId() { return id; }
    public Clinic getClinic() { return clinic; }
    public ClinicPatient getPatient() { return patient; }
    public AppointmentSlot getSlot() { return slot; }
    public ClinicStaff getDoctorStaff() { return doctorStaff; }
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
    public Instant getConsultationStartedAt() { return consultationStartedAt; }
    public Instant getConsultationCompletedAt() { return consultationCompletedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getReviewedAt() { return reviewedAt; }
    public String getReviewReason() { return reviewReason; }
    public Instant getAttendanceQrIssuedAt() { return attendanceQrIssuedAt; }
    public Instant getAttendanceCheckedInAt() { return attendanceCheckedInAt; }
    public void checkIn(AppUser checkedInBy, Instant checkedInAt) {
        if (attendanceCheckedInAt != null) throw new IllegalStateException("This patient has already checked in.");
        this.attendanceCheckedInBy = checkedInBy; this.attendanceCheckedInAt = checkedInAt;
        this.arrivalTime = checkedInAt; this.updatedAt = checkedInAt;
    }
    private void requireStatus(String expected) { if (!expected.equals(status)) throw new IllegalStateException("Appointment status does not allow this action."); }
    private static String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
