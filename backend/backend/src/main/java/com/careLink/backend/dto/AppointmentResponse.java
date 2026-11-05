package com.careLink.backend.dto;

import com.careLink.backend.entity.Appointment;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Instant;
import java.util.UUID;

public record AppointmentResponse(UUID id, UUID slotId, String patientReference, String patientName, String phone,
                                  String doctorName, LocalDate date, LocalTime startTime, LocalTime endTime,
                                  String bookingSource, String visitReason, int queueNumber, String status,
                                  String reviewReason, Instant attendanceCheckedInAt, Instant createdAt, Instant updatedAt) {
    public static AppointmentResponse from(Appointment appointment) {
        return new AppointmentResponse(appointment.getId(), appointment.getSlot() == null ? null : appointment.getSlot().getId(),
                appointment.getPatient().getReference(), appointment.getPatient().getFullName(), appointment.getPatient().getPhone(),
                appointment.getDoctorName(), appointment.getDate(), appointment.getStartTime(), appointment.getEndTime(),
                appointment.getBookingSource(), appointment.getVisitReason(), appointment.getQueueNumber(), appointment.getStatus(),
                appointment.getReviewReason(), appointment.getAttendanceCheckedInAt(), appointment.getCreatedAt(), appointment.getUpdatedAt());
    }
}
