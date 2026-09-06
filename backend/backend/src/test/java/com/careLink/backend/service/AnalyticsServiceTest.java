package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.careLink.backend.entity.*;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.TreatmentRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnalyticsServiceTest {
    @Test
    void returnsLiveAppointmentCountsForTheSelectedRange() {
        ClinicAccessService access = mock(ClinicAccessService.class);
        AppointmentRepository appointments = mock(AppointmentRepository.class);
        TreatmentRepository treatments = mock(TreatmentRepository.class);
        AnalyticsService service = new AnalyticsService(access, appointments, treatments);
        Clinic clinic = new Clinic("Clinic", "REG-ANALYTICS", "+6012", "clinic@example.com", "Address", "City", "State",
                "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
        ClinicPatient patient = new ClinicPatient(clinic, "PT-1", "Patient", "+6012", "900101-14-1001",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        LocalDate date = LocalDate.of(2026, 9, 6);
        Appointment waiting = new Appointment(clinic, patient, null, "Dr. Aisha Rahman", date,
                LocalTime.NOON, LocalTime.of(12, 15), "WALK_IN", "Fever", 1, null);
        ClinicPrincipal principal = new ClinicPrincipal("uid", "clinic@example.com");
        when(access.verifiedClinic(principal)).thenReturn(clinic);
        when(appointments.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), date, date))
                .thenReturn(List.of(waiting));
        when(treatments.findByClinicIdAndVisitDateBetween(clinic.getId(), date, date)).thenReturn(List.of());

        var result = service.dashboard(principal, date, date);

        assertEquals(1, result.appointments());
        assertEquals(1, result.upcoming());
        assertEquals(0, result.completed());
        assertEquals(1, result.dailyCompleted().size());
    }
}
