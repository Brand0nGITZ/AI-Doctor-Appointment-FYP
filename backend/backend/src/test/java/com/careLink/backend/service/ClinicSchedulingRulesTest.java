package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.AppointmentSlotRequest;
import com.careLink.backend.dto.ClinicProfileUpdateRequest;
import com.careLink.backend.dto.ClinicScheduleExceptionRequest;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentSlotRepository;
import com.careLink.backend.repository.ClinicScheduleExceptionRepository;
import com.careLink.backend.repository.ClinicStaffRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Lunch breaks, 30-minute slots on the hour or half hour, and the hours checks that protect existing bookings. */
class ClinicSchedulingRulesTest {
    static final String WEEKDAYS_9_TO_6 = "Monday: 09:00-18:00; Tuesday: 09:00-18:00; Wednesday: 09:00-18:00; "
            + "Thursday: 09:00-18:00; Friday: 09:00-18:00; Saturday: 09:00-13:00; Sunday: Closed";
    static final String WEEKDAY_LUNCH = "Monday: 13:00-14:00; Tuesday: 13:00-14:00; Wednesday: 13:00-14:00; "
            + "Thursday: 13:00-14:00; Friday: 13:00-14:00";
    static final ZoneId ZONE = ZoneId.of("Asia/Kuala_Lumpur");

    AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
    ClinicScheduleExceptionRepository exceptions = mock(ClinicScheduleExceptionRepository.class);
    ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
    ClinicAccessService access = mock(ClinicAccessService.class);
    ClinicPrincipal principal = new ClinicPrincipal("admin-uid", "clinic@example.com");
    Clinic clinic = new Clinic("Clinic", "REG-1", "+6012", "clinic@example.com", "Address", "City", "State", "50000",
            List.of("General Practice"), "Description", WEEKDAYS_9_TO_6, "credential.pdf");
    ClinicStaff doctor = new ClinicStaff(new AppUser("doctor-uid", "doctor@example.com", "Dr. Tan", "+6013"), clinic, "DOCTOR");
    LocalDate monday = LocalDate.now(ZONE).plusDays(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

    @BeforeEach
    void setup() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        clinic.updateBreakHours(WEEKDAY_LUNCH);
        when(access.verifiedAdminClinic(principal)).thenReturn(clinic);
        when(staff.findByIdAndClinicIdAndStaffRole(doctor.getId(), clinic.getId(), "DOCTOR")).thenReturn(Optional.of(doctor));
    }

    private ClinicScheduleService schedule() { return new ClinicScheduleService(exceptions, slots, access); }

    private AppointmentSlotService slotService() { return new AppointmentSlotService(slots, staff, access, schedule()); }

    private AppointmentSlotRequest slotAt(LocalTime start, LocalTime end) {
        return new AppointmentSlotRequest(monday, start, end, doctor.getId(), "Dr. Tan", 1, "General consultation", true);
    }

    private AppointmentSlot booked(LocalDate date, int hour, int minute) {
        AppointmentSlot slot = new AppointmentSlot(clinic, doctor, date, LocalTime.of(hour, minute),
                LocalTime.of(hour, minute).plusMinutes(20), "Dr. Tan", 1, "General consultation", true);
        slot.book();
        return slot;
    }

    @Test
    void theLunchBreakClosesTheClinicForThatHour() {
        ClinicHours.TimeRange hours = ClinicHours.weekly(WEEKDAYS_9_TO_6, WEEKDAY_LUNCH, DayOfWeek.MONDAY).orElseThrow();

        assertTrue(hours.contains(LocalTime.of(12, 30), LocalTime.of(13, 0)));
        assertFalse(hours.contains(LocalTime.of(12, 45), LocalTime.of(13, 15)));
        assertFalse(hours.contains(LocalTime.of(13, 0), LocalTime.of(13, 30)));
        assertTrue(hours.contains(LocalTime.of(14, 0), LocalTime.of(14, 30)));
        assertFalse(ClinicHours.weekly(WEEKDAYS_9_TO_6, WEEKDAY_LUNCH, DayOfWeek.SATURDAY).orElseThrow().hasBreak());
    }

    @Test
    void aLunchBreakMustSitInsideAnOpenDay() {
        assertNull(ClinicHours.breakProblem(WEEKDAYS_9_TO_6, WEEKDAY_LUNCH));
        assertTrue(ClinicHours.breakProblem(WEEKDAYS_9_TO_6, "Sunday: 13:00-14:00").contains("closed"));
        assertTrue(ClinicHours.breakProblem(WEEKDAYS_9_TO_6, "Monday: 08:00-10:00").contains("after opening"));
        assertTrue(ClinicHours.breakProblem(WEEKDAYS_9_TO_6, "Monday: lunch").contains("start and end"));
    }

    @Test
    void aSlotDuringLunchIsRefusedWithAClearMessage() {
        ApiException error = assertThrows(ApiException.class,
                () -> slotService().create(principal, slotAt(LocalTime.of(13, 0), LocalTime.of(13, 20))));

        assertEquals(409, error.getStatus().value());
        assertTrue(error.getMessage().contains("lunch break (13:00–14:00)"));
    }

    @Test
    void slotsMustStartOnTheHourOrHalfHour() {
        ApiException error = assertThrows(ApiException.class,
                () -> slotService().create(principal, slotAt(LocalTime.of(9, 15), LocalTime.of(9, 35))));

        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("hour or half hour"));
    }

    @Test
    void slotsMustLastExactlyTwentyMinutes() {
        ApiException error = assertThrows(ApiException.class,
                () -> slotService().create(principal, slotAt(LocalTime.of(9, 0), LocalTime.of(9, 30))));

        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("20 minutes"));
    }

    @Test
    void aStandardSlotIsCreated() {
        when(slots.save(any())).thenAnswer(call -> call.getArgument(0));

        var created = slotService().create(principal, slotAt(LocalTime.of(9, 30), LocalTime.of(9, 50)));

        assertEquals(LocalTime.of(9, 30), created.startTime());
    }

    @Test
    void aSpecialDateLunchCannotCoverABooking() {
        when(slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), monday, monday))
                .thenReturn(List.of(booked(monday, 13, 0)));

        ApiException error = assertThrows(ApiException.class, () -> schedule().save(principal, monday,
                new ClinicScheduleExceptionRequest(true, LocalTime.of(9, 0), LocalTime.of(18, 0),
                        LocalTime.of(12, 30), LocalTime.of(13, 30), "Staff lunch")));

        assertEquals(409, error.getStatus().value());
        assertTrue(error.getMessage().contains("13:00–13:20"));
        verify(exceptions, never()).save(any());
    }

    @Test
    void aSpecialDateKeepsItsLunchBreak() {
        when(slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(any(), any(), any())).thenReturn(List.of());
        when(exceptions.save(any())).thenAnswer(call -> call.getArgument(0));

        var saved = schedule().save(principal, monday, new ClinicScheduleExceptionRequest(true, LocalTime.of(9, 0),
                LocalTime.of(17, 0), LocalTime.of(12, 0), LocalTime.of(13, 0), null));

        assertEquals(LocalTime.of(12, 0), saved.breakStart());
        assertEquals(LocalTime.of(13, 0), saved.breakEnd());
    }

    @Test
    void aHalfEnteredLunchBreakIsRefused() {
        ApiException error = assertThrows(ApiException.class, () -> schedule().save(principal, monday,
                new ClinicScheduleExceptionRequest(true, LocalTime.of(9, 0), LocalTime.of(17, 0), LocalTime.of(12, 0), null, null)));

        assertEquals(400, error.getStatus().value());
    }

    @Test
    void newWeeklyHoursCannotStrandAnUpcomingBooking() {
        when(slots.findByClinicIdAndDateGreaterThanEqual(eq(clinic.getId()), any()))
                .thenReturn(List.of(booked(monday, 13, 0)));
        clinic.updateBreakHours(null);

        ApiException error = assertThrows(ApiException.class, () -> schedule().updateProfile(principal,
                new ClinicProfileUpdateRequest("+60377882211", "hello@clinic.my", List.of("General Practice"), null,
                        WEEKDAYS_9_TO_6, WEEKDAY_LUNCH)));

        assertEquals(409, error.getStatus().value());
        assertTrue(error.getMessage().contains("13:00–13:20 (Dr. Tan)"));
        assertNull(clinic.getBreakHours());
        verify(access, never()).updateProfile(any(), any());
        verify(slots, never()).deleteAll(any());
    }

    @Test
    void addingLunchRemovesUnbookedSlotsThatFallInsideIt() {
        AppointmentSlot duringLunch = new AppointmentSlot(clinic, doctor, monday, LocalTime.of(13, 0), LocalTime.of(13, 20),
                "Dr. Tan", 1, "General consultation", true);
        AppointmentSlot morning = new AppointmentSlot(clinic, doctor, monday, LocalTime.of(9, 0), LocalTime.of(9, 20),
                "Dr. Tan", 1, "General consultation", true);
        when(slots.findByClinicIdAndDateGreaterThanEqual(eq(clinic.getId()), any())).thenReturn(List.of(morning, duringLunch));
        when(access.updateProfile(any(), any())).thenReturn(profileResponse());
        clinic.updateBreakHours(null);

        var response = schedule().updateProfile(principal, new ClinicProfileUpdateRequest("+60377882211", "hello@clinic.my",
                List.of("General Practice"), null, WEEKDAYS_9_TO_6, WEEKDAY_LUNCH));

        verify(slots).deleteAll(List.of(duringLunch));
        assertEquals(1, response.slotsRemoved());
        assertEquals(WEEKDAY_LUNCH, clinic.getBreakHours());
    }

    @Test
    void aSpecialDateRemovesUnbookedSlotsThatNoLongerFit() {
        AppointmentSlot late = new AppointmentSlot(clinic, doctor, monday, LocalTime.of(16, 0), LocalTime.of(16, 20),
                "Dr. Tan", 1, "General consultation", true);
        when(slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), monday, monday)).thenReturn(List.of(late));
        when(exceptions.save(any())).thenAnswer(call -> call.getArgument(0));

        var saved = schedule().save(principal, monday, new ClinicScheduleExceptionRequest(true, LocalTime.of(9, 0),
                LocalTime.of(13, 0), "Half day"));

        verify(slots).deleteAll(List.of(late));
        assertEquals(1, saved.slotsRemoved());
    }

    @Test
    void lunchMustLastBetweenThirtyMinutesAndTwoHours() {
        assertTrue(ClinicHours.breakProblem(WEEKDAYS_9_TO_6, "Monday: 12:00-15:00").contains("between 30 minutes and 2 hours"));
        assertTrue(ClinicHours.breakProblem(WEEKDAYS_9_TO_6, "Monday: 13:00-13:15").contains("hour or half hour"));
        ApiException error = assertThrows(ApiException.class, () -> schedule().save(principal, monday,
                new ClinicScheduleExceptionRequest(true, LocalTime.of(9, 0), LocalTime.of(18, 0), LocalTime.of(11, 0), LocalTime.of(14, 0), null)));
        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("2 hours"));
    }

    private com.careLink.backend.dto.ClinicProfileResponse profileResponse() {
        return com.careLink.backend.dto.ClinicProfileResponse.from(clinic);
    }

    @Test
    void aBookingOnASpecialDateIsJudgedByThatDatesHours() {
        when(access.updateProfile(any(), any())).thenReturn(profileResponse());
        when(slots.findByClinicIdAndDateGreaterThanEqual(eq(clinic.getId()), any()))
                .thenReturn(List.of(booked(monday, 13, 0)));
        when(exceptions.findByClinicIdAndDateBetweenOrderByDateAsc(eq(clinic.getId()), any(), any())).thenReturn(List.of(
                new ClinicScheduleException(clinic, monday, true, LocalTime.of(9, 0), LocalTime.of(18, 0), "No lunch today")));
        var request = new ClinicProfileUpdateRequest("+60377882211", "hello@clinic.my", List.of("General Practice"), null,
                WEEKDAYS_9_TO_6, WEEKDAY_LUNCH);

        schedule().updateProfile(principal, request);

        assertEquals(WEEKDAY_LUNCH, clinic.getBreakHours());
        verify(access).updateProfile(principal, request);
    }

    @Test
    void anInvalidWeeklyLunchBreakIsRefused() {
        ApiException error = assertThrows(ApiException.class, () -> schedule().updateProfile(principal,
                new ClinicProfileUpdateRequest("+60377882211", "hello@clinic.my", List.of("General Practice"), null,
                        WEEKDAYS_9_TO_6, "Sunday: 13:00-14:00")));

        assertEquals(400, error.getStatus().value());
        verify(access, never()).updateProfile(any(), any());
    }
}
