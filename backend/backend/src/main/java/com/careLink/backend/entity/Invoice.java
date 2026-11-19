package com.careLink.backend.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

/** One invoice per treatment. Amounts mirror the treatment until the invoice is paid, then they are frozen. */
@Entity
@Table(name = "invoices")
public class Invoice {
    public static final String UNPAID = "UNPAID";
    public static final String PAID = "PAID";
    public static final String STRIPE = "STRIPE";
    public static final String COUNTER = "COUNTER";
    private static final DateTimeFormatter NUMBER_DATE = DateTimeFormatter.ofPattern("yyyyMMdd")
            .withZone(ZoneId.of("Asia/Kuala_Lumpur"));

    @Id private UUID id;
    @Column(name = "invoice_number", nullable = false, unique = true, length = 30) private String invoiceNumber;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "treatment_id", nullable = false, unique = true)
    private Treatment treatment;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "clinic_id", nullable = false)
    private Clinic clinic;
    @Column(name = "consultation_fee", nullable = false, precision = 10, scale = 2) private BigDecimal consultationFee;
    @Column(name = "medication_subtotal", nullable = false, precision = 10, scale = 2) private BigDecimal medicationSubtotal;
    @Column(name = "total_amount", nullable = false, precision = 10, scale = 2) private BigDecimal totalAmount;
    // Postgres reports char(3) as CHAR; map it as CHAR so schema validation matches the migration.
    @JdbcTypeCode(SqlTypes.CHAR) @Column(nullable = false, length = 3) private String currency;
    @Column(nullable = false, length = 20) private String status;
    @Column(name = "payment_method", length = 20) private String paymentMethod;
    @Column(name = "paid_at") private Instant paidAt;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "paid_by_user_id") private AppUser paidBy;
    @Column(name = "stripe_checkout_session_id") private String stripeCheckoutSessionId;
    @Column(name = "stripe_payment_intent_id", unique = true) private String stripePaymentIntentId;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected Invoice() {}

    public Invoice(Treatment treatment) {
        this.id = UUID.randomUUID();
        this.treatment = treatment;
        this.clinic = treatment.getClinic();
        this.currency = "MYR";
        this.status = UNPAID;
        this.createdAt = Instant.now();
        this.invoiceNumber = "INV-" + NUMBER_DATE.format(createdAt) + "-"
                + id.toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
        syncAmounts();
    }

    /** Copies the treatment's current amounts. Only allowed while unpaid. */
    public void syncAmounts() {
        if (isPaid()) throw new IllegalStateException("A paid invoice cannot be changed.");
        this.consultationFee = treatment.getConsultationFee();
        this.medicationSubtotal = treatment.getMedicationSubtotal();
        this.totalAmount = treatment.getTotalAmount();
        this.updatedAt = Instant.now();
    }

    public void recordCheckoutSession(String sessionId) {
        this.stripeCheckoutSessionId = sessionId;
        this.updatedAt = Instant.now();
    }

    public void markPaidByStripe(String sessionId, String paymentIntentId, Instant paidAt) {
        markPaid(STRIPE, paidAt, null);
        this.stripeCheckoutSessionId = sessionId;
        this.stripePaymentIntentId = paymentIntentId;
    }

    public void markPaidAtCounter(AppUser staffUser, Instant paidAt) {
        markPaid(COUNTER, paidAt, staffUser);
    }

    private void markPaid(String method, Instant at, AppUser by) {
        if (isPaid()) throw new IllegalStateException("Invoice is already paid.");
        this.status = PAID;
        this.paymentMethod = method;
        this.paidAt = at;
        this.paidBy = by;
        this.updatedAt = at;
    }

    public boolean isPaid() { return PAID.equals(status); }

    /** CareLink can't tell which visits an insurer covers, so bills of RM 100 or more are taken as claimable. */
    public static final BigDecimal CLAIM_MINIMUM = new BigDecimal("100");

    public boolean isInsuranceClaimable() { return totalAmount.compareTo(CLAIM_MINIMUM) >= 0; }

    /** Amount in the currency's smallest unit (sen), as Stripe expects. */
    public long amountInSen() { return totalAmount.movePointRight(2).longValueExact(); }

    public UUID getId() { return id; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public Treatment getTreatment() { return treatment; }
    public Clinic getClinic() { return clinic; }
    public BigDecimal getConsultationFee() { return consultationFee; }
    public BigDecimal getMedicationSubtotal() { return medicationSubtotal; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getCurrency() { return currency; }
    public String getStatus() { return status; }
    public String getPaymentMethod() { return paymentMethod; }
    public Instant getPaidAt() { return paidAt; }
    public AppUser getPaidBy() { return paidBy; }
    public String getStripeCheckoutSessionId() { return stripeCheckoutSessionId; }
    public String getStripePaymentIntentId() { return stripePaymentIntentId; }
    public Instant getCreatedAt() { return createdAt; }
}
