package com.careLink.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A clinic cancelling a booked appointment: one of the set reasons plus a message the patient sees. Both are stored together in the 500-character review reason. */
public record ClinicCancellationRequest(
        @NotBlank(message = "Choose a cancellation reason.") @Size(max = 60) String category,
        @NotBlank(message = "Enter a message for the patient.") @Size(max = 440) String reason) {}
