package com.careLink.backend.dto;

import jakarta.validation.constraints.*;

/**
 * A walk-in patient at the counter. The date of birth comes from the IC number, the arrival is the moment of
 * registration, and the doctor is the one chosen, or the one who can see the patient soonest when none is.
 */
public record WalkInRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotBlank @Size(min = 5, max = 30) String phone,
        @NotBlank @Pattern(regexp = "^[0-9]{6}-[0-9]{2}-[0-9]{4}$", message = "Use IC format YYMMDD-SS-NNNN.") String icNumber,
        @NotBlank @Pattern(regexp = "MALE|FEMALE", message = "Choose male or female.") String gender,
        @Size(max = 500) String visitReason,
        /** Empty for "no preference". */
        @Size(max = 150) String doctorName
) {}
