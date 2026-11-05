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
                new BigDecimal("50.00"), new BigDecimal("9.00"),
                List.of(new TreatmentPrescription("PCM500", "Paracetamol 500 mg", "1 tablet twice daily", 18,
                        new BigDecimal("0.50"))));
        invoice = new Invoice(treatment);
        when(invoices.findPatientInvoice(invoice.getId(), "patient-uid")).thenReturn(Optional.of(invoice));
    }

    @Test
    void paidInvoiceProducesClaimFromTheVisitRecords() throws Exception {
        invoice.markPaidAtCounter(staffUser, Instant.parse("2026-09-06T03:00:00Z"));

        var claim = service.claimFor(patient, invoice.getId());

        assertEquals("insurance-claim-" + invoice.getInvoiceNumber() + ".pdf", claim.filename());
        PdfReader pdf = new PdfReader(claim.content());
        assertEquals(1, pdf.getNumberOfPages());
        String text = new PdfTextExtractor(pdf).getTextFromPage(1);
        for (String expected : List.of("Aisha Lim", "900101-10-1234", "KL Family Clinic", "Dr. Lee", "Viral fever",
                "Paracetamol 500 mg", "RM 59.00", invoice.getInvoiceNumber(), "Paid at clinic counter",
                InsuranceClaimService.INSURER, "Not sent to any insurer"))
            assertTrue(text.contains(expected), expected);
        assertFalse(text.contains("Private note"));
    }

    @Test
    void addressDoesNotRepeatWhatTheClinicAlreadyTyped() {
        Clinic clinic = new Clinic("Clinic", "REG-2", "+6012", "c@example.com", "1 Jalan Test, Kuala Lumpur WP 50000",
                "Kuala Lumpur", "WP", "50000", List.of("General Practice"), "Description", "Mon-Fri", "credential.pdf");

        assertEquals("1 Jalan Test, Kuala Lumpur WP 50000", InsuranceClaimService.address(clinic));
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
