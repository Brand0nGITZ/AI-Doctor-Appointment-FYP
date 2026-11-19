package com.careLink.backend.service;

import com.careLink.backend.dto.CheckoutResponse;
import com.careLink.backend.dto.InvoiceResponse;
import com.careLink.backend.entity.ClinicStaff;
import com.careLink.backend.entity.Invoice;
import com.careLink.backend.entity.Treatment;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.InvoiceRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class InvoiceService {
    private static final Logger log = LoggerFactory.getLogger(InvoiceService.class);
    private static final String PAID_LOCK_MESSAGE =
            "This treatment has been paid, so it can no longer be changed.";

    private final InvoiceRepository invoices;
    private final MedicationReminderService medicationReminders;
    private final ClinicAccessService access;
    private final StripeCheckoutGateway stripe;
    private final ObjectMapper json;

    public InvoiceService(InvoiceRepository invoices, ClinicAccessService access, StripeCheckoutGateway stripe,
                          ObjectMapper json, MedicationReminderService medicationReminders) {
        this.invoices = invoices; this.access = access; this.stripe = stripe; this.json = json;
        this.medicationReminders = medicationReminders;
    }

    // ---- Treatment lifecycle (called inside TreatmentService transactions) ----

    public Invoice createFor(Treatment treatment) {
        return invoices.save(new Invoice(treatment));
    }

    /** Must be called before the treatment is modified, so a paid treatment is never touched. */
    public void ensureEditable(Treatment treatment) {
        lockedInvoiceFor(treatment).filter(Invoice::isPaid).ifPresent(invoice -> {
            throw new ApiException(HttpStatus.CONFLICT, PAID_LOCK_MESSAGE);
        });
    }

    public void syncAfterEdit(Treatment treatment) {
        Optional<Invoice> invoice = lockedInvoiceFor(treatment);
        if (invoice.isPresent()) invoice.get().syncAmounts();
        else createFor(treatment);
    }

    public void deleteFor(Treatment treatment) {
        ensureEditable(treatment);
        lockedInvoiceFor(treatment).ifPresent(invoices::delete);
    }

    private Optional<Invoice> lockedInvoiceFor(Treatment treatment) {
        return invoices.findByTreatmentIdForUpdate(treatment.getId());
    }

    // ---- Patient app ----

    @Transactional(readOnly = true)
    public List<InvoiceResponse> patientInvoices(ClinicPrincipal principal) {
        return invoices.findPatientInvoices(principal.uid()).stream().map(InvoiceResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public InvoiceResponse patientInvoice(ClinicPrincipal principal, UUID invoiceId) {
        return InvoiceResponse.from(ownInvoice(principal, invoiceId));
    }

    @Transactional
    public CheckoutResponse startCheckout(ClinicPrincipal principal, UUID invoiceId, String returnBaseUrl) {
        Invoice invoice = ownInvoice(principal, invoiceId);
        if (invoice.isPaid()) throw new ApiException(HttpStatus.CONFLICT, "This invoice has already been paid.");
        if (invoice.amountInSen() <= 0)
            throw new ApiException(HttpStatus.CONFLICT, "This invoice has nothing to pay.");
        String returnUrl = returnBaseUrl + "/payments/return?invoice=" + invoice.getId();
        StripeCheckoutGateway.CheckoutSession session =
                stripe.createCheckout(invoice, returnUrl + "&result=success", returnUrl + "&result=cancelled");
        invoice.recordCheckoutSession(session.id());
        return new CheckoutResponse(session.url());
    }

    /** CLI-142: the patient asks the treating doctor for this visit's medical report, once, after paying. */
    @Transactional
    public InvoiceResponse requestMedicalReport(ClinicPrincipal principal, UUID invoiceId) {
        Invoice invoice = ownInvoice(principal, invoiceId);
        Treatment treatment = invoice.getTreatment();
        if (!invoice.isPaid())
            throw new ApiException(HttpStatus.CONFLICT, "Pay this bill before asking for the medical report.");
        if (!invoice.isInsuranceClaimable())
            throw new ApiException(HttpStatus.CONFLICT, "Medical reports can be requested for bills of RM 100 or more.");
        if (treatment.getMedicalReport() != null)
            throw new ApiException(HttpStatus.CONFLICT, "The medical report is already ready.");
        if (treatment.getMedicalReportRequestedAt() != null)
            throw new ApiException(HttpStatus.CONFLICT, "You have already asked for this medical report.");
        if (!InvoiceResponse.treatingDoctorActive(treatment))
            throw new ApiException(HttpStatus.CONFLICT, "Please contact the clinic for this report.");
        treatment.requestMedicalReport(Instant.now());
        return InvoiceResponse.from(invoice);
    }

    private Invoice ownInvoice(ClinicPrincipal principal, UUID invoiceId) {
        return invoices.findPatientInvoice(invoiceId, principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Invoice was not found."));
    }

    // ---- Clinic portal ----

    @Transactional(readOnly = true)
    public List<InvoiceResponse> clinicInvoices(ClinicPrincipal principal) {
        ClinicStaff admin = access.verifiedAdminMembership(principal);
        return invoices.findByClinicIdOrderByCreatedAtDesc(admin.getClinic().getId()).stream()
                .map(InvoiceResponse::from).toList();
    }

    @Transactional
    public InvoiceResponse markPaidAtCounter(ClinicPrincipal principal, UUID invoiceId) {
        ClinicStaff admin = access.verifiedAdminMembership(principal);
        Invoice invoice = invoices.findByIdAndClinicIdForUpdate(invoiceId, admin.getClinic().getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Invoice was not found."));
        if (invoice.isPaid()) throw new ApiException(HttpStatus.CONFLICT, "This invoice has already been paid.");
        invoice.markPaidAtCounter(admin.getUser(), Instant.now());
        medicationReminders.scheduleFor(invoice);
        return InvoiceResponse.from(invoice);
    }

    // ---- Stripe webhook ----

    /**
     * Marks the invoice paid only for a verified Stripe event whose amount and currency match the invoice.
     * Repeated or out-of-order events are ignored, so Stripe retries never change a paid invoice.
     */
    @Transactional
    public void handleStripeEvent(String payload, String signatureHeader) {
        stripe.verifySignature(payload, signatureHeader);
        JsonNode event = json.readTree(payload);
        String type = event.path("type").asText();
        JsonNode session = event.path("data").path("object");
        boolean paid = switch (type) {
            case "checkout.session.completed" -> "paid".equals(session.path("payment_status").asText());
            case "checkout.session.async_payment_succeeded" -> true;
            default -> false;
        };
        if (!paid) return;

        UUID invoiceId = parseUuid(session.path("metadata").path("invoiceId").asText(
                session.path("client_reference_id").asText()));
        if (invoiceId == null) {
            log.warn("Stripe event {} has no CareLink invoice id", event.path("id").asText());
            return;
        }
        Invoice invoice = invoices.findByIdForUpdate(invoiceId).orElse(null);
        if (invoice == null) {
            log.warn("Stripe event {} refers to unknown invoice {}", event.path("id").asText(), invoiceId);
            return;
        }
        if (invoice.isPaid()) return;
        long amount = session.path("amount_total").asLong(-1);
        String currency = session.path("currency").asText();
        if (amount != invoice.amountInSen() || !invoice.getCurrency().equalsIgnoreCase(currency)) {
            log.warn("Stripe event {} amount {} {} does not match invoice {} total {} {}; not marking paid",
                    event.path("id").asText(), amount, currency, invoice.getInvoiceNumber(),
                    invoice.amountInSen(), invoice.getCurrency());
            return;
        }
        invoice.markPaidByStripe(session.path("id").asText(), session.path("payment_intent").asText(null),
                Instant.now());
        medicationReminders.scheduleFor(invoice);
    }

    private static UUID parseUuid(String value) {
        try {
            return value == null || value.isBlank() ? null : UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
