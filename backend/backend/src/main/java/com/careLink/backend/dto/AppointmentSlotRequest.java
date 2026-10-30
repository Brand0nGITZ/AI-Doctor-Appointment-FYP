package com.careLink.backend.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record AppointmentSlotRequest(
        @NotNull LocalDate date,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        UUID doctorId,
        @Size(max = 150) String doctorName,
        @Min(1) @Max(100) int capacity,
        @NotBlank @Size(max = 100) String appointmentType,
        boolean available
) {
    public AppointmentSlotRequest(LocalDate date, LocalTime startTime, LocalTime endTime, String doctorName,
                                  int capacity, String appointmentType, boolean available) {
        this(date, startTime, endTime, null, doctorName, capacity, appointmentType, available);
    }
}
