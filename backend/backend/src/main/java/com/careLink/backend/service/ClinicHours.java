package com.careLink.backend.service;

import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.ClinicScheduleException;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/** Reads a clinic's opening hours and lunch breaks for a date. Special dates override the weekly schedule. */
public final class ClinicHours {
    private ClinicHours() {}

    public static Optional<TimeRange> resolve(Clinic clinic, LocalDate date, ClinicScheduleException exception) {
        if (exception != null) return exception.isOpen()
                ? Optional.of(new TimeRange(exception.getStartTime(), exception.getEndTime(),
                        exception.getBreakStart(), exception.getBreakEnd()))
                : Optional.empty();
        return weekly(clinic.getOperatingHours(), clinic.getBreakHours(), date.getDayOfWeek());
    }

    /** Weekly hours for one weekday, with that day's lunch break if one is set. */
    public static Optional<TimeRange> weekly(String operatingHours, String breakHours, DayOfWeek day) {
        Optional<TimeRange> open = section(operatingHours, day).flatMap(ClinicHours::times);
        if (open.isEmpty()) return open;
        return Optional.of(section(breakHours, day).flatMap(ClinicHours::times)
                .map(lunch -> new TimeRange(open.get().start(), open.get().end(), lunch.start(), lunch.end()))
                .orElse(open.get()));
    }

    /** Checks weekly lunch breaks against the weekly hours. Returns a message for staff, or null when they are valid. */
    public static String breakProblem(String operatingHours, String breakHours) {
        for (DayOfWeek day : DayOfWeek.values()) {
            Optional<String> value = section(breakHours, day);
            if (value.isEmpty() || value.get().isBlank() || value.get().equalsIgnoreCase("None")) continue;
            Optional<TimeRange> lunch = times(value.get());
            if (lunch.isEmpty()) return "Enter the " + dayName(day) + " lunch break as a start and end time.";
            Optional<TimeRange> open = section(operatingHours, day).flatMap(ClinicHours::times);
            if (open.isEmpty()) return dayName(day) + " is closed, so it cannot have a lunch break.";
            if (!lunch.get().start().isAfter(open.get().start()) || !lunch.get().end().isBefore(open.get().end()))
                return "The " + dayName(day) + " lunch break must start after opening and end before closing.";
            String length = lunchLengthProblem(lunch.get().start(), lunch.get().end());
            if (length != null) return "The " + dayName(day) + " lunch break " + length;
        }
        return null;
    }

    static final int MIN_LUNCH_MINUTES = 30;
    static final int MAX_LUNCH_MINUTES = 120;

    /** Lunch starts and ends on the hour or half hour and lasts 30 minutes to 2 hours. Returns the rest of a sentence, or null. */
    static String lunchLengthProblem(LocalTime start, LocalTime end) {
        if (start.getMinute() % 30 != 0 || end.getMinute() % 30 != 0)
            return "must start and end on the hour or half hour.";
        long minutes = Duration.between(start, end).toMinutes();
        if (minutes < MIN_LUNCH_MINUTES || minutes > MAX_LUNCH_MINUTES)
            return "must last between 30 minutes and 2 hours.";
        return null;
    }

    static String dayName(DayOfWeek day) {
        return day.name().charAt(0) + day.name().substring(1).toLowerCase();
    }

    private static Optional<String> section(String serialized, DayOfWeek day) {
        if (serialized == null) return Optional.empty();
        String name = dayName(day);
        for (String section : serialized.split(";")) {
            int separator = section.indexOf(':');
            if (separator >= 0 && section.substring(0, separator).trim().equalsIgnoreCase(name))
                return Optional.of(section.substring(separator + 1).trim());
        }
        return Optional.empty();
    }

    private static Optional<TimeRange> times(String value) {
        if (value.equalsIgnoreCase("Closed")) return Optional.empty();
        String[] times = value.split("-", 2);
        if (times.length != 2) return Optional.empty();
        try {
            LocalTime start = LocalTime.parse(times[0].trim());
            LocalTime end = LocalTime.parse(times[1].trim());
            return end.isAfter(start) ? Optional.of(new TimeRange(start, end)) : Optional.empty();
        } catch (DateTimeParseException ignored) {
            return Optional.empty();
        }
    }

    /** Opening hours for one day. A lunch break, when set, sits strictly inside them. */
    public record TimeRange(LocalTime start, LocalTime end, LocalTime breakStart, LocalTime breakEnd) {
        public TimeRange(LocalTime start, LocalTime end) { this(start, end, null, null); }

        public boolean hasBreak() { return breakStart != null && breakEnd != null; }

        /** True when the whole appointment is within opening hours and does not touch the lunch break. */
        public boolean contains(LocalTime slotStart, LocalTime slotEnd) {
            if (slotStart.isBefore(start) || slotEnd.isAfter(end)) return false;
            return !hasBreak() || !slotStart.isBefore(breakEnd) || !slotEnd.isAfter(breakStart);
        }

        public boolean overlapsBreak(LocalTime slotStart, LocalTime slotEnd) {
            return hasBreak() && slotStart.isBefore(breakEnd) && slotEnd.isAfter(breakStart);
        }

        public String label() {
            return start + "–" + end + (hasBreak() ? " (lunch " + breakStart + "–" + breakEnd + ")" : "");
        }
    }
}
