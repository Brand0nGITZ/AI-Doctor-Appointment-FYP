package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;

import com.careLink.backend.entity.*;
import com.careLink.backend.service.ClinicHours.TimeRange;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class WalkInPlannerTest {
    static final LocalDate TODAY = LocalDate.of(2026, 11, 19);
    static final TimeRange HOURS = new TimeRange(LocalTime.of(9, 0), LocalTime.of(18, 0), LocalTime.of(13, 0), LocalTime.of(14, 0));
    static final Clinic CLINIC = new Clinic("Clinic", "REG-PLAN", "+6012", "clinic@example.com", "Address", "City", "State",
            "50000", List.of("General Practice"), null, "Monday: 09:00-18:00", "credential.pdf");
    static final ClinicPatient PATIENT = new ClinicPatient(CLINIC, "PT-1", "Siti", "+60123456789", "900101-14-1002",
            LocalDate.of(1990, 1, 1), "FEMALE", null, null);

    static Appointment visit(String source, int startHour, int startMinute) {
        LocalTime start = LocalTime.of(startHour, startMinute);
        return new Appointment(CLINIC, PATIENT, null, null, "Dr. Aisha Rahman", TODAY, start, start.plusMinutes(20), source,
                "Fever", 1, null);
    }

    static WalkInPlanner.Plan plan(List<Appointment> day, LocalTime now, Instant nowInstant) {
        return WalkInPlanner.plan(day, HOURS, now, nowInstant, 10).orElseThrow();
    }

    @Test
    void aDoctorWithNoPatientsSeesTheWalkInNowEvenWithoutAnySlots() {
        var result = plan(List.of(), LocalTime.of(10, 2), Instant.now());
        assertEquals(LocalTime.of(10, 5), result.start());
        assertEquals(LocalTime.of(10, 25), result.end());
        assertEquals(0, result.patientsAhead());
        assertFalse(result.inConsultation());
    }

    @Test
    void waitsForThePatientInConsultation() {
        Appointment consulting = visit("WALK_IN", 10, 0);
        consulting.startConsultation();
        // Five minutes into a 20-minute consultation, so about 15 minutes left.
        var result = plan(List.of(consulting), LocalTime.of(10, 5), Instant.now().plus(Duration.ofMinutes(5)));
        assertEquals(LocalTime.of(10, 20), result.start());
        assertEquals(1, result.patientsAhead());
        assertTrue(result.inConsultation());
    }

    @Test
    void joinsTheQueueBehindPatientsAlreadyWaiting() {
        Appointment waitingWalkIn = visit("WALK_IN", 10, 0);
        var result = plan(List.of(waitingWalkIn), LocalTime.of(10, 5), Instant.now());
        assertEquals(LocalTime.of(10, 25), result.start(), "after the walk-in already waiting");
        assertEquals(1, result.patientsAhead());
    }

    @Test
    void anOnlinePatientWhoHasNotArrivedDoesNotHoldUpTheQueue() {
        Appointment noShowYet = visit("ONLINE", 10, 0);
        assertEquals(LocalTime.of(10, 5), plan(List.of(noShowYet), LocalTime.of(10, 5), Instant.now()).start());
    }

    @Test
    void fitsBeforeABookedPatientOnlyWhenThereIsRoomIncludingTheBuffer() {
        Appointment booked = visit("ONLINE", 10, 30);
        // 10:05-10:25 plus a 10-minute buffer would run into the 10:30 booking, so the walk-in goes after it.
        assertEquals(LocalTime.of(11, 0), plan(List.of(booked), LocalTime.of(10, 5), Instant.now()).start());
        Appointment later = visit("ONLINE", 11, 0);
        assertEquals(LocalTime.of(10, 5), plan(List.of(later), LocalTime.of(10, 5), Instant.now()).start());
    }

    @Test
    void skipsLunchAndStopsAtClosing() {
        assertEquals(LocalTime.of(14, 0), plan(List.of(), LocalTime.of(12, 50), Instant.now()).start());
        assertTrue(WalkInPlanner.plan(List.of(), HOURS, LocalTime.of(17, 45), Instant.now(), 10).isEmpty());
    }

    @Test
    void finishedAndCancelledVisitsAreIgnored() {
        Appointment done = visit("WALK_IN", 10, 10);
        done.complete();
        Appointment cancelled = visit("ONLINE", 10, 10);
        cancelled.cancel();
        assertEquals(LocalTime.of(10, 5), plan(List.of(done, cancelled), LocalTime.of(10, 5), Instant.now()).start());
    }
}
