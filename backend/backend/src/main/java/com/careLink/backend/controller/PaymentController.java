package com.careLink.backend.controller;

import com.careLink.backend.dto.CheckoutResponse;
import com.careLink.backend.dto.InvoiceResponse;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.InsuranceClaimService;
import com.careLink.backend.service.InvoiceService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
public class PaymentController {
    private final InvoiceService service;
    private final InsuranceClaimService insuranceClaims;

    public PaymentController(InvoiceService service, InsuranceClaimService insuranceClaims) {
        this.service = service; this.insuranceClaims = insuranceClaims;
    }

    // Patient app

    @GetMapping("/api/v1/payments/invoices")
    List<InvoiceResponse> patientInvoices(@AuthenticationPrincipal ClinicPrincipal principal) {
        return service.patientInvoices(principal);
    }

    @GetMapping("/api/v1/payments/invoices/{invoiceId}")
    InvoiceResponse patientInvoice(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID invoiceId) {
        return service.patientInvoice(principal, invoiceId);
    }

    @PostMapping("/api/v1/payments/invoices/{invoiceId}/checkout")
    CheckoutResponse checkout(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID invoiceId) {
        // Stripe sends the browser back to this server, at the same address the app used to reach it.
        String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        return service.startCheckout(principal, invoiceId, baseUrl);
    }

    /** Asks the treating doctor for this paid visit's medical report (CLI-142). */
    @PostMapping("/api/v1/payments/invoices/{invoiceId}/medical-report-request")
    InvoiceResponse requestMedicalReport(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID invoiceId) {
        return service.requestMedicalReport(principal, invoiceId);
    }

    /** Both documents unlock once the invoice is paid and the doctor has written the medical report. */
    @GetMapping("/api/v1/payments/invoices/{invoiceId}/insurance-claim")
    ResponseEntity<byte[]> insuranceClaim(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID invoiceId) {
        return pdf(insuranceClaims.claimFor(principal, invoiceId));
    }

    @GetMapping("/api/v1/payments/invoices/{invoiceId}/medical-report")
    ResponseEntity<byte[]> medicalReport(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID invoiceId) {
        return pdf(insuranceClaims.medicalReportFor(principal, invoiceId));
    }

    private static ResponseEntity<byte[]> pdf(InsuranceClaimService.PdfFile file) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .body(file.content());
    }

    // Stripe (public, verified by signature)

    @PostMapping(value = "/api/v1/payments/stripe/webhook", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Void> stripeWebhook(@RequestBody String payload,
                                       @RequestHeader(value = "Stripe-Signature", required = false) String signature) {
        service.handleStripeEvent(payload, signature);
        return ResponseEntity.ok().build();
    }

    /** Page Stripe Checkout returns to; it hands control back to the app through the carelink:// deep link. */
    @GetMapping(value = "/payments/return", produces = MediaType.TEXT_HTML_VALUE)
    String paymentReturn(@RequestParam UUID invoice, @RequestParam String result) {
        boolean success = "success".equals(result);
        String deepLink = "carelink://app/payments/confirm?invoice=" + invoice + "&result=" + (success ? "success" : "cancelled");
        String message = success ? "Payment submitted. Returning to CareLink…" : "Payment cancelled. Returning to CareLink…";
        return """
                <!doctype html><html><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>CareLink payment</title>
                <style>body{font-family:sans-serif;text-align:center;padding:48px 16px;color:#1f2937}
                a{display:inline-block;margin-top:24px;padding:14px 24px;background:#0f766e;color:#fff;
                border-radius:10px;text-decoration:none;font-weight:600}</style></head>
                <body><p>%s</p><a href="%s">Return to CareLink</a>
                <script>window.location.href = "%s";</script></body></html>
                """.formatted(message, deepLink, deepLink);
    }

    // Clinic portal (admin)

    @GetMapping("/api/invoices")
    List<InvoiceResponse> clinicInvoices(@AuthenticationPrincipal ClinicPrincipal principal) {
        return service.clinicInvoices(principal);
    }

    @PatchMapping("/api/invoices/{invoiceId}/counter-payment")
    InvoiceResponse markPaidAtCounter(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable UUID invoiceId) {
        return service.markPaidAtCounter(principal, invoiceId);
    }
}
