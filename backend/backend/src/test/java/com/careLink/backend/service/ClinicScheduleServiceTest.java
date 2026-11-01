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
}
