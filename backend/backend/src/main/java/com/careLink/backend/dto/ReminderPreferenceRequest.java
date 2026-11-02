package com.careLink.backend.dto;

import jakarta.validation.constraints.NotNull;

public record ReminderPreferenceRequest(@NotNull Boolean appointmentReminders) {}
