package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.*;
import java.util.UUID;

@Entity
@Table(name = "clinic_schedule_exceptions",
        uniqueConstraints = @UniqueConstraint(name = "uq_clinic_schedule_exception", columnNames = {"clinic_id", "exception_date"}))
public class ClinicScheduleException {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "clinic_id", nullable = false) private Clinic clinic;
    @Column(name = "exception_date", nullable = false) private LocalDate date;
    @Column(name = "is_open", nullable = false) private boolean open;
    @Column(name = "start_time") private LocalTime startTime;
    @Column(name = "end_time") private LocalTime endTime;
    @Column(name = "break_start") private LocalTime breakStart;
    @Column(name = "break_end") private LocalTime breakEnd;
    @Column(length = 200) private String note;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected ClinicScheduleException() {}

    public ClinicScheduleException(Clinic clinic, LocalDate date, boolean open, LocalTime startTime,
                                   LocalTime endTime, String note) {
        this.id = UUID.randomUUID(); this.clinic = clinic; this.date = date; this.createdAt = Instant.now();
        update(open, startTime, endTime, note); this.createdAt = this.updatedAt;
    }

    public void update(boolean open, LocalTime startTime, LocalTime endTime, String note) {
        update(open, startTime, endTime, null, null, note);
    }

    public void update(boolean open, LocalTime startTime, LocalTime endTime, LocalTime breakStart, LocalTime breakEnd, String note) {
        this.open = open; this.startTime = open ? startTime : null; this.endTime = open ? endTime : null;
        this.breakStart = open ? breakStart : null; this.breakEnd = open ? breakEnd : null;
        this.note = note == null || note.isBlank() ? null : note.trim(); this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Clinic getClinic() { return clinic; }
    public LocalDate getDate() { return date; }
    public boolean isOpen() { return open; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
    public LocalTime getBreakStart() { return breakStart; }
    public LocalTime getBreakEnd() { return breakEnd; }
    public String getNote() { return note; }
}
