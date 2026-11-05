package com.careLink.backend.dto;

/** A setting left out stays as it is. */
public record ReminderPreferenceRequest(Boolean appointmentReminders, Boolean medicationReminders) {}
