package com.careLink.backend.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;

public record MedicalReportUpdateRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 200) String provider,
        @NotNull @PastOrPresent LocalDate reportDate,
        @NotBlank @Pattern(regexp = "Lab results|Imaging|Prescriptions|Medical certificate|Other") String category) {}
