package com.careLink.backend.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalTime;

public record AppointmentSlotRequest(
        @NotNull LocalDate date,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotBlank @Size(max = 150) String doctorName,
        @Min(1) @Max(100) int capacity,
        @NotBlank @Size(max = 100) String appointmentType,
        boolean available
) {}
