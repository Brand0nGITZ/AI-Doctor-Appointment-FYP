package com.careLink.backend.dto;

import com.careLink.backend.entity.AppointmentSlot;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record PatientSlotResponse(UUID id, UUID clinicId, UUID doctorId, LocalDate date, LocalTime startTime,
                                  LocalTime endTime, String doctorName, String appointmentType, int remainingCapacity) {
    public static PatientSlotResponse from(AppointmentSlot slot) {
        return new PatientSlotResponse(slot.getId(), slot.getClinic().getId(),
                slot.getDoctorStaff() == null ? null : slot.getDoctorStaff().getId(), slot.getDate(), slot.getStartTime(),
                slot.getEndTime(), slot.getDoctorName(), slot.getAppointmentType(),
                slot.getCapacity() - slot.getBookedCount());
    }
}
