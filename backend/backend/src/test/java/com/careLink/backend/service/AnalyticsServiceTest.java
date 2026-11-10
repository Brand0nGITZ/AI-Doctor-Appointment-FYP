package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.careLink.backend.entity.*;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.AppointmentSlotRepository;
import com.careLink.backend.repository.InvoiceRepository;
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
        InvoiceRepository invoices = mock(InvoiceRepository.class);
        AnalyticsService service = new AnalyticsService(access, appointments, invoices, mock(AppointmentSlotRepository.class), mock(TreatmentRepository.class));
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
        AnalyticsService service = new AnalyticsService(access, appointments, invoices, mock(AppointmentSlotRepository.class), mock(TreatmentRepository.class));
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

    @Test
    void reportsPeakTimesSlotUseWorkloadAndDiagnoses() {
        ClinicAccessService access = mock(ClinicAccessService.class);
        AppointmentRepository appointments = mock(AppointmentRepository.class);
        AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
        TreatmentRepository treatments = mock(TreatmentRepository.class);
        AnalyticsService service = new AnalyticsService(access, appointments, mock(InvoiceRepository.class), slots, treatments);
        Clinic clinic = new Clinic("Clinic", "REG-PEAK", "+6012", "clinic@example.com", "Address", "City", "State",
                "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
        ClinicPatient patient = new ClinicPatient(clinic, "PT-1", "Patient", "+6012", "900101-14-1001",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        ClinicPrincipal principal = new ClinicPrincipal("uid", "clinic@example.com");
        LocalDate monday = LocalDate.of(2026, 11, 9);
        LocalDate tuesday = monday.plusDays(1);
        Appointment tenA = visit(clinic, patient, "Dr. Lee", monday, 10, "ONLINE");
        Appointment tenB = visit(clinic, patient, "Dr. Lee", tuesday, 10, "WALK_IN");
        Appointment tenC = visit(clinic, patient, "Dr. Tan", monday, 10, "ONLINE");
        Appointment twoPm = visit(clinic, patient, "Dr. Tan", monday, 14, "ONLINE");
        Appointment noonCancelled = visit(clinic, patient, "Dr. Tan", monday, 12, "ONLINE");
        noonCancelled.cancel();
        AppointmentSlot used = new AppointmentSlot(clinic, monday, LocalTime.of(10, 0), LocalTime.of(10, 30), "Dr. Lee", 1, "Consultation", true);
        used.book();
        AppointmentSlot open = new AppointmentSlot(clinic, monday, LocalTime.of(15, 0), LocalTime.of(15, 30), "Dr. Lee", 1, "Consultation", true);
        AppointmentSlot hidden = new AppointmentSlot(clinic, monday, LocalTime.of(16, 0), LocalTime.of(16, 30), "Dr. Lee", 1, "Consultation", false);
        when(access.verifiedClinic(principal)).thenReturn(clinic);
        when(appointments.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), monday, tuesday))
                .thenReturn(List.of(tenA, tenB, tenC, twoPm, noonCancelled));
        when(slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), monday, tuesday))
                .thenReturn(List.of(used, open, hidden));
        List<Treatment> diagnoses = List.of(treatment("Flu"), treatment(" flu "), treatment("Migraine"));
        when(treatments.findByClinicIdAndVisitDateBetween(clinic.getId(), monday, tuesday)).thenReturn(diagnoses);

        var result = service.dashboard(principal, monday, tuesday);

        assertEquals(List.of(10), result.peakHours());
        assertEquals(List.of("Monday"), result.busiestDays());
        assertEquals(3, result.hourlyDemand().get(0).appointments());
        assertEquals(10, result.hourlyDemand().get(0).hour());
        assertEquals(15, result.hourlyDemand().get(result.hourlyDemand().size() - 1).hour());
        assertEquals(0, result.hourlyDemand().get(2).appointments(), "cancelled visits are not demand");
        assertEquals(2, result.slotsOffered());
        assertEquals(50, result.slotUtilization());
        assertEquals(20, result.cancellationRate());
        assertEquals(4, result.onlineBookings());
        assertEquals(1, result.walkIns());
        assertEquals("Dr. Lee", result.doctorWorkload().get(0).doctorName());
        assertEquals(2, result.doctorWorkload().get(0).appointments());
        assertEquals("Flu", result.topDiagnoses().get(0).diagnosis());
        assertEquals(2, result.topDiagnoses().get(0).count());
    }

    @Test
    void theHourlyChartFollowsOpeningHoursAndCountsEarlierVisitsSeparately() {
        ClinicAccessService access = mock(ClinicAccessService.class);
        AppointmentRepository appointments = mock(AppointmentRepository.class);
        AnalyticsService service = new AnalyticsService(access, appointments, mock(InvoiceRepository.class),
                mock(AppointmentSlotRepository.class), mock(TreatmentRepository.class));
        Clinic clinic = new Clinic("Clinic", "REG-HOURS", "+6012", "clinic@example.com", "Address", "City", "State", "50000",
                List.of("General Practice"), null, "Monday: 09:00-18:00; Tuesday: 09:00-18:00; Saturday: 09:00-13:00; Sunday: Closed",
                "credential.pdf");
        clinic.updateBreakHours("Monday: 13:00-14:00");
        ClinicPatient patient = new ClinicPatient(clinic, "PT-1", "Patient", "+6012", "900101-14-1001",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        ClinicPrincipal principal = new ClinicPrincipal("uid", "clinic@example.com");
        LocalDate monday = LocalDate.of(2026, 11, 9);
        // Three walk-ins before opening would otherwise make 8 AM look like the peak.
        List<Appointment> visits = List.of(visit(clinic, patient, "Dr. Lee", monday, 8, "WALK_IN"),
                visit(clinic, patient, "Dr. Lee", monday, 8, "WALK_IN"), visit(clinic, patient, "Dr. Lee", monday, 8, "WALK_IN"),
                visit(clinic, patient, "Dr. Lee", monday, 10, "ONLINE"), visit(clinic, patient, "Dr. Tan", monday, 10, "ONLINE"));
        when(access.verifiedClinic(principal)).thenReturn(clinic);
        when(appointments.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), monday, monday)).thenReturn(visits);

        var result = service.dashboard(principal, monday, monday);

        assertEquals(9, result.openingHour());
        assertEquals(17, result.closingHour());
        assertEquals(9, result.hourlyDemand().getFirst().hour());
        assertEquals(17, result.hourlyDemand().getLast().hour());
        assertEquals(List.of(10), result.peakHours());
        assertEquals(3, result.outsideHoursAppointments());
        assertEquals(List.of(13), result.hourlyDemand().stream().filter(hour -> hour.lunchBreak()).map(hour -> hour.hour()).toList());
    }

    @Test
    void anEmptyPeriodHasNoPeakRatherThanAMadeUpOne() {
        ClinicAccessService access = mock(ClinicAccessService.class);
        AnalyticsService service = new AnalyticsService(access, mock(AppointmentRepository.class), mock(InvoiceRepository.class),
                mock(AppointmentSlotRepository.class), mock(TreatmentRepository.class));
        ClinicPrincipal principal = new ClinicPrincipal("uid", "clinic@example.com");
        when(access.verifiedClinic(principal)).thenReturn(new Clinic("Clinic", "REG-EMPTY", "+6012", "clinic@example.com", "Address",
                "City", "State", "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf"));

        var result = service.dashboard(principal, LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 10));

        assertEquals(List.of(), result.peakHours());
        assertEquals(List.of(), result.busiestDays());
        assertEquals(List.of(), result.hourlyDemand());
        assertEquals(0, result.noShowRate());
        assertNull(result.averageWaitMinutes());
    }

    private static Appointment visit(Clinic clinic, ClinicPatient patient, String doctor, LocalDate date, int hour, String source) {
        return new Appointment(clinic, patient, null, doctor, date, LocalTime.of(hour, 0), LocalTime.of(hour, 30),
                source, "Fever", 1, null);
    }

    private static Treatment treatment(String diagnosis) {
        Treatment treatment = mock(Treatment.class);
        when(treatment.getDiagnosis()).thenReturn(diagnosis);
        return treatment;
    }

    private static Invoice invoice(Clinic clinic, String total) {
        Treatment treatment = new Treatment(clinic);
        treatment.update("PT-1", "Patient", "Dr. Lee", LocalDate.of(2026, 9, 6), "Fever", null,
                new java.math.BigDecimal(total), java.math.BigDecimal.ZERO, List.of());
        return new Invoice(treatment);
    }
}
