package com.careLink.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DoctorCreateRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @Size(max = 30)
        @jakarta.validation.constraints.Pattern(
                regexp = "^$|^(?:\\+?60|0)1\\d(?:[ -]?\\d){7,8}$",
                message = "Enter a valid Malaysian mobile number, for example +6012 345 6789.")
        String phone,
        @NotBlank @jakarta.validation.constraints.Pattern(regexp = "FULL|PROVISIONAL|TPC",
                message = "Select a valid MMC registration type.") String registrationType,
        @NotBlank @Size(max = 100) String registrationNumber,
        @NotBlank @Size(max = 150) String speciality
) {}
