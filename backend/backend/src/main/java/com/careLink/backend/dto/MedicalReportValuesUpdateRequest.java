package com.careLink.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record MedicalReportValuesUpdateRequest(
        @NotEmpty @Size(max = 100) List<@Valid MedicalReportValueUpdateRequest> values) {}
