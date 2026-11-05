package com.careLink.backend.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthRequests {
    private AuthRequests() {}

    public enum AccountType { PATIENT, CLINIC }

    public record Registration(
            @NotBlank @Size(max = 120)
            @Pattern(regexp = PatientInputRules.NAME, message = PatientInputRules.NAME_MESSAGE) String fullName,
            @NotBlank @Size(max = 30)
            @Pattern(regexp = PatientInputRules.PHONE, message = PatientInputRules.PHONE_MESSAGE) String phone,
            @NotBlank @Size(max = 40) String identityNumber) {}

    public record ProfileUpdate(
            @NotBlank @Size(max = 120)
            @Pattern(regexp = PatientInputRules.NAME, message = PatientInputRules.NAME_MESSAGE) String fullName,
            @NotBlank @Size(max = 30)
            @Pattern(regexp = PatientInputRules.PHONE, message = PatientInputRules.PHONE_MESSAGE) String phone) {}

    public record ClinicUpdate(@NotBlank @Size(max = 500) String operatingHours) {}
}
