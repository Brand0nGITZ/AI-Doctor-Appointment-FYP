package com.careLink.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record PatientBookingRequest(@NotNull UUID slotId,
                                    @NotBlank @Size(max = 500) String visitReason) {}
