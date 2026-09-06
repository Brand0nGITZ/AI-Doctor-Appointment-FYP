package com.careLink.backend.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthRequests {
    private AuthRequests() {}

    public enum AccountType { PATIENT, CLINIC }

    public record Registration(
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Size(min = 5, max = 30) String phone,
            @NotBlank @Size(max = 40) String identityNumber) {}

    public record ProfileUpdate(@NotBlank @Size(max = 120) String fullName,
                                @NotBlank @Size(min = 5, max = 30) String phone) {}

    public record ClinicUpdate(@NotBlank @Size(max = 500) String operatingHours) {}
}
