package com.careLink.backend.dto;

import jakarta.validation.constraints.Size;

public record AppointmentDecisionRequest(@Size(max = 500) String reason) {}
