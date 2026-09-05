package com.careLink.backend.dto;

import jakarta.validation.constraints.*;

public record PrescriptionRequest(
        @NotBlank @Size(max = 40) String medicationCode,
        @NotBlank @Size(max = 150) String dosage,
        @Min(1) @Max(500) int quantity
) {}
