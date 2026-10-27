package com.careLink.backend.dto;

import com.careLink.backend.entity.Appointment;
import com.careLink.backend.entity.Clinic;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record PatientBookingResponse(UUID appointmentId, String reference, UUID clinicId, String clinicName,
                                     String clinicAddress, UUID slotId, String doctorName, String appointmentType,
                                     LocalDate date, LocalTime startTime, LocalTime endTime, String visitReason,
                                     String status, Long triageSessionId) {
    public static PatientBookingResponse from(Appointment appointment, Clinic clinic) {
        return new PatientBookingResponse(appointment.getId(),
                "CL-" + appointment.getId().toString().substring(0, 8).toUpperCase(), clinic.getId(), clinic.getName(),
                clinic.getAddress() + ", " + clinic.getPostcode() + " " + clinic.getCity(),
                appointment.getSlot().getId(), appointment.getDoctorName(), appointment.getSlot().getAppointmentType(),
                appointment.getDate(), appointment.getStartTime(), appointment.getEndTime(),
                appointment.getVisitReason(), appointment.getStatus(),
                appointment.getTriageConsultation() == null ? null : appointment.getTriageConsultation().getId());
    }
}
