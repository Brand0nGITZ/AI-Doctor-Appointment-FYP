package com.careLink.backend.service;

import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.ClinicScheduleException;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.Optional;

public final class ClinicHours {
    private ClinicHours() {}

    public static Optional<TimeRange> resolve(Clinic clinic, LocalDate date, ClinicScheduleException exception) {
        if (exception != null) return exception.isOpen()
                ? Optional.of(new TimeRange(exception.getStartTime(), exception.getEndTime())) : Optional.empty();
        String day = date.getDayOfWeek().name().charAt(0) + date.getDayOfWeek().name().substring(1).toLowerCase();
        for (String section : clinic.getOperatingHours().split(";")) {
            int separator = section.indexOf(':');
            if (separator < 0 || !section.substring(0, separator).trim().equalsIgnoreCase(day)) continue;
            String value = section.substring(separator + 1).trim();
            if (value.equalsIgnoreCase("Closed")) return Optional.empty();
            String[] times = value.split("-", 2);
            try {
                if (times.length == 2) return Optional.of(new TimeRange(LocalTime.parse(times[0].trim()), LocalTime.parse(times[1].trim())));
            } catch (DateTimeParseException ignored) { return Optional.empty(); }
        }
        return Optional.empty();
    }

    public record TimeRange(LocalTime start, LocalTime end) {
        public boolean contains(LocalTime slotStart, LocalTime slotEnd) {
            return !slotStart.isBefore(start) && !slotEnd.isAfter(end);
        }
    }
}
