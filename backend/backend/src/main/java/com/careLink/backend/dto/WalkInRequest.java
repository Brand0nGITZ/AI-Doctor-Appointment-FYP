package com.careLink.backend.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record WalkInRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotBlank @Size(min = 5, max = 30) String phone,
        @NotBlank @Pattern(regexp = "^[0-9]{6}-[0-9]{2}-[0-9]{4}$", message = "Use IC format YYMMDD-SS-NNNN.") String icNumber,
        @NotNull @Past LocalDate dateOfBirth,
        @NotBlank @Pattern(regexp = "MALE|FEMALE|OTHER|PREFER_NOT_TO_SAY") String gender,
        @Size(min = 5, max = 30) String emergencyContact,
        @Size(max = 1000) String knownAllergies,
        @NotNull LocalDate appointmentDate,
        @NotNull LocalTime arrivalTime,
        @NotBlank @Size(max = 500) String visitReason,
        @NotBlank @Size(max = 150) String doctorName,
        UUID slotId,
        @NotNull LocalTime startTime
) {}
