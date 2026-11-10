package com.careLink.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Creates the same slots on every open day in a date range within one month.
 * Days the clinic is closed, and slots outside a day's hours or during lunch, are skipped.
 */
public record SlotBatchRequest(@NotNull LocalDate from, @NotNull LocalDate to,
                               @NotEmpty @Size(max = 30) List<@Valid Entry> slots) {

    /** One slot to repeat on each day: who, when it starts (on the hour or half hour) and what kind it is. */
    public record Entry(@NotNull UUID doctorId, @NotNull LocalTime startTime,
                        @NotBlank @Size(max = 100) String appointmentType) {}
}
