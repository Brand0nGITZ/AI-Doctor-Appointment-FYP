package com.careLink.backend.dto;

import com.careLink.backend.entity.Appointment;
import com.careLink.backend.entity.Clinic;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record PatientBookingResponse(UUID appointmentId, String reference, UUID clinicId, String clinicName,
                                     String clinicAddress, UUID slotId, String doctorName, String appointmentType,
                                     LocalDate date, LocalTime startTime, LocalTime endTime, String visitReason,
                                     String status, String decisionMessage, Long triageSessionId, AttendanceQrResponse attendanceQr,
                                     Boolean upcoming, UUID doctorId, WaitEstimateResponse waitEstimate) {
    public static PatientBookingResponse from(Appointment appointment, Clinic clinic) {
        var slot = appointment.getSlot();
        return new PatientBookingResponse(appointment.getId(),
                "CL-" + appointment.getId().toString().substring(0, 8).toUpperCase(), clinic.getId(), clinic.getName(),
                clinic.getAddress() + ", " + clinic.getPostcode() + " " + clinic.getCity(),
                slot == null ? null : slot.getId(), appointment.getDoctorName(),
                slot == null ? "Walk-in consultation" : slot.getAppointmentType(),
                appointment.getDate(), appointment.getStartTime(), appointment.getEndTime(),
                appointment.getVisitReason(), appointment.getStatus(), appointment.getReviewReason(),
                appointment.getTriageConsultation() == null ? null : appointment.getTriageConsultation().getId(), null, null,
                appointment.getDoctorStaff() == null ? null : appointment.getDoctorStaff().getId(), null);
    }

    public static PatientBookingResponse from(Appointment appointment, Clinic clinic, AttendanceQrResponse attendanceQr, boolean upcoming,
                                              WaitEstimateResponse waitEstimate) {
        PatientBookingResponse base = from(appointment, clinic);
        return new PatientBookingResponse(base.appointmentId(), base.reference(), base.clinicId(), base.clinicName(),
                base.clinicAddress(), base.slotId(), base.doctorName(), base.appointmentType(), base.date(),
                base.startTime(), base.endTime(), base.visitReason(), base.status(), base.decisionMessage(), base.triageSessionId(), attendanceQr, upcoming, base.doctorId(), waitEstimate);
    }
}
