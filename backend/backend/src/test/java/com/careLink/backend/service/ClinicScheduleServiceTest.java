package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.ClinicScheduleExceptionRequest;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentSlotRepository;
import com.careLink.backend.repository.ClinicScheduleExceptionRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.junit.jupiter.api.Test;

class ClinicScheduleServiceTest {
    ClinicScheduleExceptionRepository exceptions = mock(ClinicScheduleExceptionRepository.class);
    AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
    ClinicAccessService access = mock(ClinicAccessService.class);
    ClinicScheduleService service = new ClinicScheduleService(exceptions, slots, access);
    ClinicPrincipal principal = new ClinicPrincipal("admin-uid", "clinic@example.com");
    Clinic clinic = new Clinic("Clinic", "REG-1", "+6012", "clinic@example.com", "Address", "City", "State", "50000",
            List.of("General Practice"), "Description",
            "Monday: 09:00-18:00; Tuesday: Closed; Wednesday: 09:00-18:00; Thursday: 09:00-18:00; Friday: 09:00-18:00; Saturday: Closed; Sunday: Closed",
            "clinics/admin-uid/credentials/doc.pdf");

    @Test
    void weeklyClosedDayRejectsAppointmentTimes() {
        LocalDate tuesday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        assertTrue(service.hours(clinic, tuesday).isEmpty());
        ApiException error = assertThrows(ApiException.class,
                () -> service.requireAllows(clinic, tuesday, LocalTime.of(10, 0), LocalTime.of(10, 30)));
        assertTrue(error.getMessage().contains("closed"));
    }

    @Test
    void specialOpeningOverridesARegularClosedDay() {
        LocalDate tuesday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        when(exceptions.findByClinicIdAndDate(clinic.getId(), tuesday)).thenReturn(Optional.of(
                new ClinicScheduleException(clinic, tuesday, true, LocalTime.of(10, 0), LocalTime.of(14, 0), "Special clinic")));
        assertTrue(service.hours(clinic, tuesday).orElseThrow().contains(LocalTime.of(10, 30), LocalTime.of(11, 0)));
    }

    @Test
    void allowedKeepsOnlySlotsInsideHoursUsingOneLookup() {
        Clinic neighbour = new Clinic("Neighbour", "REG-2", "+6013", "other@example.com", "Address", "City", "State", "50000",
                List.of("General Practice"), "Description", clinic.getOperatingHours().replace("Wednesday: 09:00-18:00", "Wednesday: 09:00-17:00"),
                "clinics/other-uid/credentials/doc.pdf");
        LocalDate monday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        LocalDate tuesday = monday.plusDays(1), wednesday = monday.plusDays(2), saturday = monday.plusDays(5);
        when(exceptions.findByClinicIdInAndDateBetween(any(), eq(monday), eq(saturday))).thenReturn(List.of(
                new ClinicScheduleException(clinic, wednesday, false, null, null, "Staff training"),
                new ClinicScheduleException(clinic, saturday, true, LocalTime.of(10, 0), LocalTime.of(14, 0), "Special clinic")));
        AppointmentSlot regular = slot(clinic, monday, 10), afterClosing = slot(clinic, monday, 18);
        AppointmentSlot weeklyClosed = slot(clinic, tuesday, 10), specialClosed = slot(clinic, wednesday, 10);
        AppointmentSlot otherClinicSameDay = slot(neighbour, wednesday, 10);
        AppointmentSlot specialOpen = slot(clinic, saturday, 10), outsideSpecialHours = slot(clinic, saturday, 15);

        List<AppointmentSlot> kept = service.allowed(List.of(regular, afterClosing, weeklyClosed, specialClosed,
                otherClinicSameDay, specialOpen, outsideSpecialHours), monday, saturday);

        assertEquals(List.of(regular, otherClinicSameDay, specialOpen), kept);
        verify(exceptions, times(1)).findByClinicIdInAndDateBetween(any(), eq(monday), eq(saturday));
        verify(exceptions, never()).findByClinicIdAndDate(any(), any());
    }

    private static AppointmentSlot slot(Clinic owner, LocalDate date, int hour) {
        return new AppointmentSlot(owner, date, LocalTime.of(hour, 0), LocalTime.of(hour, 30), "Dr. Lee", 1, "Consultation", true);
    }

    @Test
    void dateCannotBeClosedWhileItHasABookedSlot() {
        LocalDate date = LocalDate.now().plusDays(2);
        AppointmentSlot booked = new AppointmentSlot(clinic, date, LocalTime.of(9, 0), LocalTime.of(9, 30),
                "Dr. Lee", 1, "Consultation", true);
        booked.book();
        when(access.verifiedAdminClinic(principal)).thenReturn(clinic);
        when(slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), date, date))
                .thenReturn(List.of(booked));

        ApiException error = assertThrows(ApiException.class,
                () -> service.save(principal, date, new ClinicScheduleExceptionRequest(false, null, null, "Holiday")));

        assertEquals(409, error.getStatus().value());
        assertTrue(error.getMessage().contains("booked appointment slot"));
        verify(exceptions, never()).save(any());
    }

    /** A service whose clock reads 22:00 today in the clinic's zone, with the given slots on that day. */
    private ClinicScheduleService at2200(LocalDate today, AppointmentSlot... daySlots) {
        when(access.verifiedAdminClinic(principal)).thenReturn(clinic);
        when(slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), today, today))
                .thenReturn(List.of(daySlots));
        when(exceptions.save(any())).thenAnswer(call -> call.getArgument(0));
        ZoneId zone = ZoneId.of("Asia/Kuala_Lumpur");
        return new ClinicScheduleService(exceptions, slots, access,
                Clock.fixed(today.atTime(22, 0).atZone(zone).toInstant(), zone));
    }

    private AppointmentSlot booked(LocalDate date, LocalTime start, LocalTime end) {
        AppointmentSlot slot = new AppointmentSlot(clinic, date, start, end, "Dr. Lee", 1, "Consultation", true);
        slot.book();
        return slot;
    }

    @Test
    void finishedBookingsTodayDoNotBlockNewHours() {
        LocalDate today = LocalDate.of(2026, 11, 5);
        var service = at2200(today, booked(today, LocalTime.of(3, 15), LocalTime.of(3, 30)));

        var saved = service.save(principal, today,
                new ClinicScheduleExceptionRequest(true, LocalTime.of(9, 0), LocalTime.of(23, 59), null));

        assertEquals(LocalTime.of(23, 59), saved.endTime());
        verify(exceptions).save(any());
    }

    @Test
    void finishedBookingsTodayDoNotStopTheRestOfTheDayClosing() {
        LocalDate today = LocalDate.of(2026, 11, 5);
        var service = at2200(today, booked(today, LocalTime.of(3, 15), LocalTime.of(3, 30)));

        service.save(principal, today, new ClinicScheduleExceptionRequest(false, null, null, "Closed early"));

        verify(exceptions).save(any());
    }

    @Test
    void upcomingBookingsStillBlockAndAreNamedInTheError() {
        LocalDate today = LocalDate.of(2026, 11, 5);
        var service = at2200(today, booked(today, LocalTime.of(3, 15), LocalTime.of(3, 30)),
                booked(today, LocalTime.of(22, 30), LocalTime.of(23, 0)));

        ApiException error = assertThrows(ApiException.class, () -> service.save(principal, today,
                new ClinicScheduleExceptionRequest(true, LocalTime.of(9, 0), LocalTime.of(22, 0), null)));

        assertEquals(409, error.getStatus().value());
        assertTrue(error.getMessage().contains("22:30–23:00"));
        assertFalse(error.getMessage().contains("03:15"));
        verify(exceptions, never()).save(any());
    }

    @Test
    void aBookingStillInProgressCountsAsUpcoming() {
        LocalDate today = LocalDate.of(2026, 11, 5);
        var service = at2200(today, booked(today, LocalTime.of(21, 45), LocalTime.of(22, 15)));

        assertThrows(ApiException.class, () -> service.save(principal, today,
                new ClinicScheduleExceptionRequest(false, null, null, null)));
    }
}
