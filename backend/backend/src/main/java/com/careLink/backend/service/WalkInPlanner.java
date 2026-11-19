package com.careLink.backend.service;

import com.careLink.backend.entity.Appointment;
import com.careLink.backend.service.ClinicHours.TimeRange;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * When a doctor can see a walk-in who has just arrived. Walk-ins join the doctor's queue instead of needing a created
 * slot: they go after the patient in consultation and the patients already waiting, and fit into the first gap
 * before a booked patient's time, outside lunch and before closing.
 */
public final class WalkInPlanner {
    private WalkInPlanner() {}

    public static final int MINUTES = AppointmentSlotService.SLOT_MINUTES;
    private static final Set<String> LIVE = Set.of("WAITING", "IN_CONSULTATION", "PENDING_REVIEW");
    private static final long MIN_MINUTES_LEFT_IN_CONSULTATION = 5;

    /** The walk-in's estimated consultation time, and how many patients the doctor sees before them. */
    public record Plan(LocalTime start, LocalTime end, int patientsAhead, boolean inConsultation) {}

    /**
     * @param day the doctor's appointments today
     * @param hours today's opening hours and lunch
     * @param now the clinic's local time now
     * @param nowInstant the same moment, to measure how long a consultation has been running
     * @param bufferMinutes the gap kept before and after a booked patient
     */
    public static Optional<Plan> plan(List<Appointment> day, TimeRange hours, LocalTime now, Instant nowInstant, int bufferMinutes) {
        List<Appointment> live = day.stream().filter(appointment -> LIVE.contains(appointment.getStatus()))
                .sorted(Comparator.comparing(Appointment::getStartTime)).toList();
        LocalTime cursor = later(roundUp(now), hours.start());
        int ahead = 0;
        boolean inConsultation = false;
        for (Appointment appointment : live) {
            if (!"IN_CONSULTATION".equals(appointment.getStatus())) continue;
            inConsultation = true;
            ahead++;
            cursor = later(cursor, roundUp(now.plusMinutes(minutesLeft(appointment, nowInstant))));
        }
        // Patients already at the clinic whose turn has come go first, one after another.
        List<Appointment> fixed = new ArrayList<>();
        for (Appointment appointment : live) {
            if ("IN_CONSULTATION".equals(appointment.getStatus())) continue;
            boolean due = appointment.getStartTime().isBefore(cursor);
            if (due && arrived(appointment)) {
                ahead++;
                cursor = cursor.plusMinutes(Duration.between(appointment.getStartTime(), appointment.getEndTime()).toMinutes());
            } else if (!due) {
                fixed.add(appointment);
            }
            // A booked patient who has not arrived by their time does not hold the doctor up.
        }
        LocalTime start = cursor;
        for (int guard = 0; guard < 200; guard++) {
            LocalTime end = start.plusMinutes(MINUTES);
            if (end.isBefore(start) || end.isAfter(hours.end())) return Optional.empty();
            if (hours.breakStart() != null && start.isBefore(hours.breakEnd()) && end.isAfter(hours.breakStart())) {
                start = hours.breakEnd();
                continue;
            }
            LocalTime candidate = start;
            Optional<Appointment> clash = fixed.stream().filter(booked -> candidate.isBefore(booked.getEndTime().plusMinutes(bufferMinutes))
                    && end.plusMinutes(bufferMinutes).isAfter(booked.getStartTime())).findFirst();
            if (clash.isPresent()) {
                start = clash.get().getEndTime().plusMinutes(bufferMinutes);
                continue;
            }
            int before = (int) fixed.stream().filter(booked -> booked.getStartTime().isBefore(candidate)).count();
            return Optional.of(new Plan(start, end, ahead + before, inConsultation));
        }
        return Optional.empty();
    }

    /** Walk-ins are at the clinic once registered; online patients once they check in. */
    private static boolean arrived(Appointment appointment) {
        return !"ONLINE".equals(appointment.getBookingSource()) || appointment.getAttendanceCheckedInAt() != null;
    }

    private static long minutesLeft(Appointment appointment, Instant now) {
        long booked = Duration.between(appointment.getStartTime(), appointment.getEndTime()).toMinutes();
        if (appointment.getConsultationStartedAt() == null) return booked;
        long used = Duration.between(appointment.getConsultationStartedAt(), now).toMinutes();
        return Math.max(MIN_MINUTES_LEFT_IN_CONSULTATION, booked - used);
    }

    private static LocalTime later(LocalTime left, LocalTime right) {
        return left.isAfter(right) ? left : right;
    }

    /** Estimates are shown to the nearest 5 minutes. */
    private static LocalTime roundUp(LocalTime time) {
        int minutes = time.getHour() * 60 + time.getMinute() + (time.getSecond() > 0 || time.getNano() > 0 ? 1 : 0);
        int rounded = (minutes + 4) / 5 * 5;
        return rounded >= 24 * 60 ? LocalTime.of(23, 59) : LocalTime.of(rounded / 60, rounded % 60);
    }
}
