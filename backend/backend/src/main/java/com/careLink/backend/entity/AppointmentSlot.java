package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "appointment_slots")
public class AppointmentSlot {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "clinic_id", nullable = false)
    private Clinic clinic;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "doctor_staff_id") private ClinicStaff doctorStaff;
    @Column(name = "slot_date", nullable = false) private LocalDate date;
    @Column(name = "start_time", nullable = false) private LocalTime startTime;
    @Column(name = "end_time", nullable = false) private LocalTime endTime;
    @Column(name = "doctor_name", nullable = false, length = 150) private String doctorName;
    @Column(nullable = false) private int capacity;
    @Column(name = "booked_count", nullable = false) private int bookedCount;
    @Column(name = "appointment_type", nullable = false, length = 100) private String appointmentType;
    @Column(name = "is_available", nullable = false) private boolean available;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected AppointmentSlot() {}

    public AppointmentSlot(Clinic clinic, LocalDate date, LocalTime startTime, LocalTime endTime,
                           String doctorName, int capacity, String appointmentType, boolean available) {
        this(clinic, null, date, startTime, endTime, doctorName, capacity, appointmentType, available);
    }

    public AppointmentSlot(Clinic clinic, ClinicStaff doctorStaff, LocalDate date, LocalTime startTime, LocalTime endTime,
                           String doctorName, int capacity, String appointmentType, boolean available) {
        this.id = UUID.randomUUID();
        this.clinic = clinic;
        this.doctorStaff = doctorStaff;
        this.bookedCount = 0;
        this.createdAt = Instant.now();
        update(date, startTime, endTime, doctorName, capacity, appointmentType, available);
        this.createdAt = this.updatedAt;
    }

    public void update(LocalDate date, LocalTime startTime, LocalTime endTime, String doctorName,
                       int capacity, String appointmentType, boolean available) {
        this.date = date;
        this.startTime = startTime;
        this.endTime = endTime;
        this.doctorName = doctorName.trim();
        this.capacity = capacity;
        this.appointmentType = appointmentType.trim();
        this.available = available;
        this.updatedAt = Instant.now();
    }

    public void update(ClinicStaff doctorStaff, LocalDate date, LocalTime startTime, LocalTime endTime,
                       String doctorName, int capacity, String appointmentType, boolean available) {
        this.doctorStaff = doctorStaff;
        update(date, startTime, endTime, doctorName, capacity, appointmentType, available);
    }

    public UUID getId() { return id; }
    public Clinic getClinic() { return clinic; }
    public ClinicStaff getDoctorStaff() { return doctorStaff; }
    public LocalDate getDate() { return date; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public String getDoctorName() { return doctorName; }
    public int getCapacity() { return capacity; }
    public int getBookedCount() { return bookedCount; }
    public void book() {
        if (bookedCount >= capacity) throw new IllegalStateException("Appointment slot is full.");
        bookedCount++;
        updatedAt = Instant.now();
    }
    public void release() {
        if (bookedCount > 0) bookedCount--;
        updatedAt = Instant.now();
    }
    public String getAppointmentType() { return appointmentType; }
    public boolean isAvailable() { return available; }
}
