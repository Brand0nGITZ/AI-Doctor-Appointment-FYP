package com.careLink.backend.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public record ClinicProfileUpdateRequest(
        @NotBlank @Size(max = 30)
        @Pattern(regexp = "^\\+?60[0-9\\s-]{8,16}$", message = "Use a valid Malaysian phone number beginning with +60.")
        String phone,
        @NotBlank @Email @Size(max = 255) String email,
        @NotEmpty List<@NotBlank @Size(max = 80) String> specialities,
        @Size(max = 2000) String description,
        @NotBlank @Size(max = 4000) String operatingHours,
        @Size(max = 4000) String breakHours
) {
    public ClinicProfileUpdateRequest(String phone, String email, List<String> specialities, String description,
                                      String operatingHours) {
        this(phone, email, specialities, description, operatingHours, null);
    }
}
