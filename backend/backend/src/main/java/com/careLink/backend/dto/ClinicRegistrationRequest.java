package com.careLink.backend.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public record ClinicRegistrationRequest(
        @NotBlank @Size(max = 200) String clinicName,
        @NotBlank @Size(max = 80) String registrationNumber,
        @NotBlank @Email @Size(max = 255) String clinicEmail,
        @NotBlank @Size(max = 30) String phoneNumber,
        @NotBlank String address,
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(max = 100) String state,
        @NotBlank @Size(max = 20) String postcode,
        @NotEmpty List<@NotBlank @Size(max = 80) String> specialities,
        @Size(max = 2000) String description,
        @NotBlank @Size(max = 4000) String operatingHours
) {}
