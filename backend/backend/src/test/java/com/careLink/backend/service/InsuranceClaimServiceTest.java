package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.DoctorProfileRepository;
import com.careLink.backend.repository.InvoiceRepository;
import com.careLink.backend.security.ClinicPrincipal;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class InsuranceClaimServiceTest {
    InvoiceRepository invoices = mock(InvoiceRepository.class);
    InsuranceClaimService service = new InsuranceClaimService(invoices, mock(DoctorProfileRepository.class));
    ClinicPrincipal patient = new ClinicPrincipal("patient-uid", "patient@example.com");
    AppUser staffUser = new AppUser("admin-uid", "admin@example.com", "Admin Tan", "+6012");
    Invoice invoice;

    @BeforeEach
    void setup() {
        Clinic clinic = new Clinic("KL Family Clinic", "REG-INV", "+60312345678", "clinic@example.com", "1 Jalan Test",
                "Kuala Lumpur", "WP", "50000", List.of("General Practice"), "Description", "Mon-Fri", "credential.pdf");
        ClinicStaff doctor = new ClinicStaff(new AppUser("doc-uid", "doc@example.com", "Dr. Lee", "+6012"), clinic, "DOCTOR");
        ClinicPatient clinicPatient = new ClinicPatient(clinic, "PT-1", "Aisha Lim", "+60198765432", "900101-10-1234",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        Appointment appointment = new Appointment(clinic, clinicPatient, null, doctor, "Dr. Lee", LocalDate.of(2026, 9, 6),
                LocalTime.of(10, 0), LocalTime.of(10, 15), "ONLINE", "Fever", 1, null);
        Treatment treatment = new Treatment(clinic, doctor, appointment);
        treatment.update("PT-1", "Aisha Lim", "Dr. Lee", LocalDate.of(2026, 9, 6), "Viral fever", "Private note",
                new BigDecimal("100.00"), new BigDecimal("9.00"),
                List.of(new TreatmentPrescription("PCM500", "Paracetamol 500 mg", "1 tablet twice daily", 18,
                        new BigDecimal("0.50"))));
        treatment.writeMedicalReport("Fever and body ache for 3 days, with a sore throat and dry cough. No breathing difficulty.",
                "Viral fever with dehydration",
                "Paracetamol for fever; fluids for dehydration. Reviewed again if the fever lasts beyond five days or worsens.");
        invoice = new Invoice(treatment);
        when(invoices.findPatientInvoice(invoice.getId(), "patient-uid")).thenReturn(Optional.of(invoice));
    }

    @Test
    void paidInvoiceProducesClaimFromTheVisitRecordsAndMedicalReport() throws Exception {
        invoice.markPaidAtCounter(staffUser, Instant.parse("2026-09-06T03:00:00Z"));

        var claim = service.claimFor(patient, invoice.getId());

        assertEquals("insurance-claim-" + invoice.getInvoiceNumber() + ".pdf", claim.filename());
        PdfReader pdf = new PdfReader(claim.content());
        assertEquals(1, pdf.getNumberOfPages());
        String text = new PdfTextExtractor(pdf).getTextFromPage(1);
        for (String expected : List.of("Aisha Lim", "900101-10-1234", "KL Family Clinic", "Dr. Lee",
                "Medical report", "Fever and body ache for 3 days", "Viral fever with dehydration",
                "Paracetamol for fever; fluids for dehydration", "No doctor's signature or clinic stamp is included.",
                "Paracetamol 500 mg", "RM 109.00", invoice.getInvoiceNumber(), "Paid at clinic counter",
                InsuranceClaimService.INSURER, "Not sent to any insurer"))
            assertTrue(text.contains(expected), expected);
        assertFalse(text.contains("Private note"));
    }

    @Test
    void paidInvoiceGivesTheMedicalReportOnItsOwnWithoutClaimOrCharges() throws Exception {
        invoice.markPaidAtCounter(staffUser, Instant.parse("2026-09-06T03:00:00Z"));

        var report = service.medicalReportFor(patient, invoice.getId());

        assertEquals("medical-report-" + invoice.getInvoiceNumber() + ".pdf", report.filename());
        String text = new PdfTextExtractor(new PdfReader(report.content())).getTextFromPage(1);
        for (String expected : List.of("Medical Report", "Aisha Lim", "900101-10-1234", "KL Family Clinic", "Dr. Lee",
                "Fever and body ache for 3 days", "Viral fever with dehydration",
                "Paracetamol for fever; fluids for dehydration", "No doctor's signature or clinic stamp is included."))
            assertTrue(text.contains(expected), expected);
        for (String absent : List.of("Insurance", InsuranceClaimService.INSURER, "RM 109.00", "Private note"))
            assertFalse(text.contains(absent), absent);
    }

    @Test
    void medicalReportStaysLockedUntilPaid() {
        var error = assertThrows(ApiException.class, () -> service.medicalReportFor(patient, invoice.getId()));
        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        assertEquals("The medical report unlocks once this invoice is paid.", error.getMessage());
    }

    @Test
    void addressDoesNotRepeatWhatTheClinicAlreadyTyped() {
        Clinic clinic = new Clinic("Clinic", "REG-2", "+6012", "c@example.com", "1 Jalan Test, Kuala Lumpur WP 50000",
                "Kuala Lumpur", "WP", "50000", List.of("General Practice"), "Description", "Mon-Fri", "credential.pdf");

        assertEquals("1 Jalan Test, Kuala Lumpur WP 50000", InsuranceClaimService.address(clinic));
    }

    @Test
    void paidInvoiceHasNoClaimUntilTheDoctorWritesTheMedicalReport() {
        Treatment unreported = new Treatment(invoice.getClinic(), invoice.getTreatment().getDoctorStaff(),
                invoice.getTreatment().getAppointment());
        unreported.update("PT-1", "Aisha Lim", "Dr. Lee", LocalDate.of(2026, 9, 6), "Viral fever", null,
                new BigDecimal("50.00"), BigDecimal.ZERO, List.of());
        Invoice waiting = new Invoice(unreported);
        waiting.markPaidAtCounter(staffUser, Instant.parse("2026-09-06T03:00:00Z"));
        when(invoices.findPatientInvoice(waiting.getId(), "patient-uid")).thenReturn(Optional.of(waiting));

        var error = assertThrows(ApiException.class, () -> service.claimFor(patient, waiting.getId()));
        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        assertTrue(error.getMessage().contains("medical report"));
    }

    @Test
    void billsUnderRm100HaveNoClaimButStillHaveTheReport() {
        Invoice small = new Invoice(invoice.getTreatment());
        invoice.getTreatment().update("PT-1", "Aisha Lim", "Dr. Lee", LocalDate.of(2026, 9, 6), "Viral fever", null,
                new BigDecimal("99.99"), BigDecimal.ZERO, List.of());
        small.syncAmounts();
        small.markPaidAtCounter(staffUser, Instant.parse("2026-09-06T03:00:00Z"));
        when(invoices.findPatientInvoice(small.getId(), "patient-uid")).thenReturn(Optional.of(small));

        var error = assertThrows(ApiException.class, () -> service.claimFor(patient, small.getId()));
        assertEquals("Insurance claims are for bills of RM 100 or more.", error.getMessage());
        assertNotNull(service.medicalReportFor(patient, small.getId()));
    }

    @Test
    void unpaidInvoiceHasNoClaim() {
        var error = assertThrows(ApiException.class, () -> service.claimFor(patient, invoice.getId()));
        assertEquals(HttpStatus.CONFLICT, error.getStatus());
    }

    @Test
    void anotherPatientsInvoiceIsNotFound() {
        var error = assertThrows(ApiException.class, () -> service.claimFor(patient, UUID.randomUUID()));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
    }
}
