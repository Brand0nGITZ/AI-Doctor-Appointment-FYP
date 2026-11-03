package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.careLink.backend.entity.*;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.InvoiceRepository;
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
        InvoiceRepository invoices = mock(InvoiceRepository.class);
        AnalyticsService service = new AnalyticsService(access, appointments, invoices);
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
        when(invoices.findClinicInvoicesForVisits(clinic.getId(), date, date)).thenReturn(List.of());

        var result = service.dashboard(principal, date, date);

        assertEquals(1, result.appointments());
        assertEquals(1, result.upcoming());
        assertEquals(0, result.completed());
        assertEquals(1, result.dailyCompleted().size());
    }

    @Test
    void revenueCountsOnlyPaidInvoicesAndReportsOutstandingSeparately() {
        ClinicAccessService access = mock(ClinicAccessService.class);
        AppointmentRepository appointments = mock(AppointmentRepository.class);
        InvoiceRepository invoices = mock(InvoiceRepository.class);
        AnalyticsService service = new AnalyticsService(access, appointments, invoices);
        Clinic clinic = new Clinic("Clinic", "REG-REVENUE", "+6012", "clinic@example.com", "Address", "City", "State",
                "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
        LocalDate date = LocalDate.of(2026, 9, 6);
        Invoice paid = invoice(clinic, "40.00");
        paid.markPaidAtCounter(new AppUser("admin", "a@example.com", "Admin", "+6012"), java.time.Instant.now());
        Invoice unpaid = invoice(clinic, "25.50");
        ClinicPrincipal principal = new ClinicPrincipal("uid", "clinic@example.com");
        when(access.verifiedClinic(principal)).thenReturn(clinic);
        when(appointments.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), date, date))
                .thenReturn(List.of());
        when(invoices.findClinicInvoicesForVisits(clinic.getId(), date, date)).thenReturn(List.of(paid, unpaid));

        var result = service.dashboard(principal, date, date);

        assertEquals(new java.math.BigDecimal("40.00"), result.revenue());
        assertEquals(new java.math.BigDecimal("25.50"), result.outstanding());
    }

    private static Invoice invoice(Clinic clinic, String total) {
        Treatment treatment = new Treatment(clinic);
        treatment.update("PT-1", "Patient", "Dr. Lee", LocalDate.of(2026, 9, 6), "Fever", null,
                new java.math.BigDecimal(total), java.math.BigDecimal.ZERO, List.of());
        return new Invoice(treatment);
    }
}
