package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.InvoiceRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

class InvoiceServiceTest {
    static final String WEBHOOK_SECRET = "whsec_test_secret";

    InvoiceRepository invoices = mock(InvoiceRepository.class);
    ClinicAccessService access = mock(ClinicAccessService.class);
    StripeCheckoutGateway realStripe = new StripeCheckoutGateway("", WEBHOOK_SECRET);
    StripeCheckoutGateway stripe = spy(realStripe);
    MedicationReminderService medicationReminders = mock(MedicationReminderService.class);
    InvoiceService service = new InvoiceService(invoices, access, stripe, JsonMapper.builder().build(), medicationReminders);
    ClinicPrincipal patient = new ClinicPrincipal("patient-uid", "patient@example.com");
    ClinicPrincipal adminPrincipal = new ClinicPrincipal("admin-uid", "admin@example.com");
    Clinic clinic = new Clinic("Clinic", "REG-INV", "+6012", "clinic@example.com", "Address", "City", "State", "50000",
            List.of("General Practice"), "Description", "Mon-Fri", "credential.pdf");
    AppUser adminUser = new AppUser("admin-uid", "admin@example.com", "Admin Tan", "+6012");
    Treatment treatment;
    Invoice invoice;

    @BeforeEach
    void setup() {
        ClinicStaff doctor = new ClinicStaff(new AppUser("doc-uid", "doc@example.com", "Dr. Lee", "+6012"), clinic, "DOCTOR");
        ClinicPatient clinicPatient = new ClinicPatient(clinic, "PT-1", "Aisha Lim", "+6012", "900101-10-1234",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        Appointment appointment = new Appointment(clinic, clinicPatient, null, doctor, "Dr. Lee", LocalDate.of(2026, 9, 6),
                LocalTime.of(10, 0), LocalTime.of(10, 15), "ONLINE", "Fever", 1, null);
        treatment = new Treatment(clinic, doctor, appointment);
        treatment.update("PT-1", "Aisha Lim", "Dr. Lee", LocalDate.of(2026, 9, 6), "Viral fever", null,
                new BigDecimal("50.00"), new BigDecimal("9.00"),
                List.of(new TreatmentPrescription("PCM500", "Paracetamol 500 mg", "1 tablet twice daily", 10,
                        new BigDecimal("0.50"))));
        invoice = new Invoice(treatment);
        when(invoices.save(any(Invoice.class))).thenAnswer(call -> call.getArgument(0));
        when(invoices.findByIdForUpdate(invoice.getId())).thenReturn(Optional.of(invoice));
        when(invoices.findByTreatmentIdForUpdate(treatment.getId())).thenReturn(Optional.of(invoice));
        when(invoices.findPatientInvoice(invoice.getId(), "patient-uid")).thenReturn(Optional.of(invoice));
    }

    @Test
    void patientAsksForTheMedicalReportOnceAfterPaying() {
        var unpaid = assertThrows(ApiException.class, () -> service.requestMedicalReport(patient, invoice.getId()));
        assertEquals("Pay this bill before asking for the medical report.", unpaid.getMessage());

        treatment.update("PT-1", "Aisha Lim", "Dr. Lee", LocalDate.of(2026, 9, 6), "Viral fever", null,
                new BigDecimal("100.00"), BigDecimal.ZERO, List.of());
        invoice.syncAmounts();
        invoice.markPaidAtCounter(adminUser, java.time.Instant.now());
        var sent = service.requestMedicalReport(patient, invoice.getId());
        assertNotNull(sent.medicalReportRequestedAt());
        assertEquals(sent.medicalReportRequestedAt().plus(java.time.Duration.ofDays(7)), sent.medicalReportDueAt());
        assertEquals("+6012", sent.clinicPhone());

        var again = assertThrows(ApiException.class, () -> service.requestMedicalReport(patient, invoice.getId()));
        assertEquals("You have already asked for this medical report.", again.getMessage());
    }

    @Test
    void billsUnderRm100CannotAskForAReport() {
        invoice.markPaidAtCounter(adminUser, java.time.Instant.now());

        var small = assertThrows(ApiException.class, () -> service.requestMedicalReport(patient, invoice.getId()));
        assertEquals("Medical reports can be requested for bills of RM 100 or more.", small.getMessage());
        assertNull(treatment.getMedicalReportRequestedAt());
    }

    @Test
    void noRequestGoesToADoctorWhoHasLeft() {
        treatment.update("PT-1", "Aisha Lim", "Dr. Lee", LocalDate.of(2026, 9, 6), "Viral fever", null,
                new BigDecimal("100.00"), BigDecimal.ZERO, List.of());
        invoice.syncAmounts();
        invoice.markPaidAtCounter(adminUser, java.time.Instant.now());
        treatment.getDoctorStaff().getUser().setActive(false);

        assertFalse(com.careLink.backend.dto.InvoiceResponse.from(invoice).treatingDoctorActive());
        var left = assertThrows(ApiException.class, () -> service.requestMedicalReport(patient, invoice.getId()));
        assertEquals("Please contact the clinic for this report.", left.getMessage());
        assertNull(treatment.getMedicalReportRequestedAt());
    }

    @Test
    void invoiceCopiesTreatmentAmountsWithoutTax() {
        var created = service.createFor(treatment);

        assertEquals(new BigDecimal("59.00"), created.getTotalAmount());
        assertEquals(5900, created.amountInSen());
        assertEquals("MYR", created.getCurrency());
        assertEquals("UNPAID", created.getStatus());
        assertTrue(created.getInvoiceNumber().matches("INV-\\d{8}-[0-9A-F]{6}"));
    }

    @Test
    void unpaidInvoiceFollowsTreatmentEdits() {
        treatment.update("PT-1", "Aisha Lim", "Dr. Lee", LocalDate.of(2026, 9, 6), "Viral fever", null,
                new BigDecimal("80.00"), BigDecimal.ZERO, List.of());

        service.syncAfterEdit(treatment);

        assertEquals(new BigDecimal("80.00"), invoice.getTotalAmount());
    }

    @Test
    void paidInvoiceBlocksTreatmentEditAndDelete() {
        invoice.markPaidAtCounter(adminUser, Instant.now());

        assertEquals(409, assertThrows(ApiException.class, () -> service.ensureEditable(treatment)).getStatus().value());
        assertEquals(409, assertThrows(ApiException.class, () -> service.deleteFor(treatment)).getStatus().value());
        verify(invoices, never()).delete(any());
    }

    @Test
    void verifiedCheckoutCompletedEventMarksInvoicePaid() {
        String payload = event("checkout.session.completed", "paid", 5900, "myr");

        service.handleStripeEvent(payload, sign(payload));

        assertTrue(invoice.isPaid());
        assertEquals("STRIPE", invoice.getPaymentMethod());
        assertEquals("pi_123", invoice.getStripePaymentIntentId());
        assertNull(invoice.getPaidBy());
        verify(medicationReminders).scheduleFor(invoice);
    }

    @Test
    void repeatedStripeEventDoesNotChangePaidInvoice() {
        String payload = event("checkout.session.completed", "paid", 5900, "myr");
        service.handleStripeEvent(payload, sign(payload));
        Instant firstPaidAt = invoice.getPaidAt();

        assertDoesNotThrow(() -> service.handleStripeEvent(payload, sign(payload)));

        assertEquals(firstPaidAt, invoice.getPaidAt());
        verify(medicationReminders, times(1)).scheduleFor(invoice);
    }

    @Test
    void forgedSignatureIsRejectedAndInvoiceStaysUnpaid() {
        String payload = event("checkout.session.completed", "paid", 5900, "myr");

        ApiException error = assertThrows(ApiException.class,
                () -> service.handleStripeEvent(payload, "t=1,v1=deadbeef"));

        assertEquals(400, error.getStatus().value());
        assertFalse(invoice.isPaid());
    }

    @Test
    void amountMismatchDoesNotMarkInvoicePaid() {
        String payload = event("checkout.session.completed", "paid", 100, "myr");

        service.handleStripeEvent(payload, sign(payload));

        assertFalse(invoice.isPaid());
    }

    @Test
    void pendingFpxPaymentIsPaidOnlyWhenItSucceeds() {
        String pending = event("checkout.session.completed", "unpaid", 5900, "myr");
        service.handleStripeEvent(pending, sign(pending));
        assertFalse(invoice.isPaid());

        String succeeded = event("checkout.session.async_payment_succeeded", "paid", 5900, "myr");
        service.handleStripeEvent(succeeded, sign(succeeded));
        assertTrue(invoice.isPaid());
    }

    @Test
    void checkoutRecordsSessionAndReturnsStripeUrl() {
        doReturn(new StripeCheckoutGateway.CheckoutSession("cs_test_1", "https://checkout.stripe.com/c/pay/cs_test_1"))
                .when(stripe).createCheckout(any(), anyString(), anyString());

        var response = service.startCheckout(patient, invoice.getId(), "http://10.0.2.2:8080");

        assertEquals("https://checkout.stripe.com/c/pay/cs_test_1", response.checkoutUrl());
        assertEquals("cs_test_1", invoice.getStripeCheckoutSessionId());
        verify(stripe).createCheckout(invoice,
                "http://10.0.2.2:8080/payments/return?invoice=" + invoice.getId() + "&result=success",
                "http://10.0.2.2:8080/payments/return?invoice=" + invoice.getId() + "&result=cancelled");
    }

    @Test
    void paidInvoiceCannotStartAnotherCheckout() {
        invoice.markPaidAtCounter(adminUser, Instant.now());

        ApiException error = assertThrows(ApiException.class,
                () -> service.startCheckout(patient, invoice.getId(), "http://localhost:8080"));

        assertEquals(409, error.getStatus().value());
        verify(stripe, never()).createCheckout(any(), anyString(), anyString());
    }

    @Test
    void checkoutWithoutStripeKeyExplainsCounterPayment() {
        ApiException error = assertThrows(ApiException.class,
                () -> service.startCheckout(patient, invoice.getId(), "http://localhost:8080"));

        assertEquals(503, error.getStatus().value());
    }

    @Test
    void otherPatientsCannotSeeOrPayTheInvoice() {
        ClinicPrincipal stranger = new ClinicPrincipal("someone-else", "x@example.com");

        assertEquals(404, assertThrows(ApiException.class,
                () -> service.patientInvoice(stranger, invoice.getId())).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class,
                () -> service.startCheckout(stranger, invoice.getId(), "http://localhost:8080")).getStatus().value());
    }

    @Test
    void clinicAdminMarksInvoicePaidAtCounter() {
        ClinicStaff admin = new ClinicStaff(adminUser, clinic, "ADMIN");
        when(access.verifiedAdminMembership(adminPrincipal)).thenReturn(admin);
        when(invoices.findByIdAndClinicIdForUpdate(invoice.getId(), clinic.getId())).thenReturn(Optional.of(invoice));

        var response = service.markPaidAtCounter(adminPrincipal, invoice.getId());

        assertEquals("PAID", response.status());
        assertEquals("COUNTER", response.paymentMethod());
        assertEquals("Admin Tan", response.paidByName());
        assertEquals(409, assertThrows(ApiException.class,
                () -> service.markPaidAtCounter(adminPrincipal, invoice.getId())).getStatus().value());
        verify(medicationReminders, times(1)).scheduleFor(invoice);
    }

    @Test
    void nonAdminCannotMarkCounterPayment() {
        ClinicPrincipal doctorPrincipal = new ClinicPrincipal("doc-uid", "doc@example.com");
        when(access.verifiedAdminMembership(doctorPrincipal))
                .thenThrow(new ApiException(HttpStatus.FORBIDDEN, "Clinic administrator access is required."));

        assertEquals(403, assertThrows(ApiException.class,
                () -> service.markPaidAtCounter(doctorPrincipal, invoice.getId())).getStatus().value());
        assertFalse(invoice.isPaid());
    }

    private String event(String type, String paymentStatus, long amount, String currency) {
        return """
                {"id":"evt_1","type":"%s","data":{"object":{"id":"cs_test_1","object":"checkout.session",
                "payment_status":"%s","amount_total":%d,"currency":"%s","payment_intent":"pi_123",
                "client_reference_id":"%s","metadata":{"invoiceId":"%s"}}}}
                """.formatted(type, paymentStatus, amount, currency, invoice.getId(), invoice.getId());
    }

    /** Builds a Stripe-Signature header the same way Stripe does (HMAC-SHA256 over "timestamp.payload"). */
    private static String sign(String payload) {
        try {
            long timestamp = Instant.now().getEpochSecond();
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
            return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
