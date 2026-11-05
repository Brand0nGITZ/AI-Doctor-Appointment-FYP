package com.careLink.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MedicalReportValueUpdateRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Pattern(regexp = "[<>]?\\d+(?:\\.\\d+)?|[A-Za-z][A-Za-z .-]{0,39}", message = "must be a laboratory result") String value) {}
