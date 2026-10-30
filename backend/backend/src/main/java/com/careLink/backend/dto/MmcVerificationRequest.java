package com.careLink.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record MmcVerificationRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotBlank @Pattern(regexp = "FULL|PROVISIONAL|TPC", message = "Select a valid MMC registration type.")
        String registrationType,
        @NotBlank @Size(max = 100) String registrationNumber
) {}
