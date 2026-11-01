package com.careLink.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AppointmentDecisionRequest(@NotBlank @Size(max = 500) String reason) {}
