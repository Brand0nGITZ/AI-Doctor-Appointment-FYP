package com.careLink.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TreatmentMedicalReportRequest(
        @NotBlank @Size(max = 4000) String symptoms,
        @NotBlank @Size(max = 300) String diagnosis,
        @NotBlank @Size(max = 4000) String treatmentReasons
) {}
