package com.careLink.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClinicVerificationDecisionRequest(
        @NotBlank(message = "Select an approval decision.") String decision,
        @Size(max = 1000, message = "Decision reason must not exceed 1000 characters.") String rejectionReason) {}
