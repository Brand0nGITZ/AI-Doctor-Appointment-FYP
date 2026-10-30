package com.careLink.backend.dto;

import com.careLink.backend.entity.AppointmentSlot;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record AppointmentSlotResponse(
        UUID id,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        UUID doctorId,
        String doctorName,
        int capacity,
        int bookedCount,
        String appointmentType,
        boolean available
) {
    public static AppointmentSlotResponse from(AppointmentSlot slot) {
        return new AppointmentSlotResponse(slot.getId(), slot.getDate(), slot.getStartTime(), slot.getEndTime(),
                slot.getDoctorStaff() == null ? null : slot.getDoctorStaff().getId(),
                slot.getDoctorName(), slot.getCapacity(), slot.getBookedCount(), slot.getAppointmentType(),
                slot.isAvailable() && slot.getBookedCount() < slot.getCapacity());
    }
}
