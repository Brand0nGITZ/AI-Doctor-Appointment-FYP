package com.careLink.backend.dto;

import jakarta.validation.constraints.*;
import java.time.LocalTime;
import java.util.List;

public record PrescriptionRequest(
        @NotBlank @Size(max = 40) String medicationCode,
        @NotBlank @Size(max = 150) String dosage,
        @Min(1) @Max(500) int quantity,
        /** Optional. Left out, the usual times for the dosage are used. */
        @Size(max = 3) List<LocalTime> reminderTimes
) {}
