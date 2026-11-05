package com.careLink.backend.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record PatientRescheduleRequest(@NotNull UUID slotId) {}
