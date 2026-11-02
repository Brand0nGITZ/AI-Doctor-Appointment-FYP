package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Delivery log for one reminder of one appointment; its uniqueness prevents duplicates. */
@Entity
@Table(name = "appointment_reminders")
public class AppointmentReminder {
    public static final String DAY_BEFORE = "DAY_BEFORE";
    public static final String HOUR_BEFORE = "HOUR_BEFORE";
    public static final String SENT = "SENT";
    public static final String FAILED = "FAILED";
    public static final String SKIPPED = "SKIPPED";

    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false)
    private Appointment appointment;
    @Column(name = "reminder_type", nullable = false, length = 20) private String reminderType;
    @Column(nullable = false, length = 20) private String status;
    @Column(length = 300) private String detail;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    protected AppointmentReminder() {}

    public AppointmentReminder(Appointment appointment, String reminderType, String status, String detail) {
        this.id = UUID.randomUUID();
        this.appointment = appointment;
        this.reminderType = reminderType;
        this.status = status;
        this.detail = detail == null || detail.length() <= 300 ? detail : detail.substring(0, 300);
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Appointment getAppointment() { return appointment; }
    public String getReminderType() { return reminderType; }
    public String getStatus() { return status; }
    public String getDetail() { return detail; }
}
