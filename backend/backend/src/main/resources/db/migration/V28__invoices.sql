CREATE TABLE invoices (
    id UUID PRIMARY KEY,
    invoice_number VARCHAR(30) NOT NULL UNIQUE,
    treatment_id UUID NOT NULL UNIQUE REFERENCES treatments(id),
    clinic_id UUID NOT NULL REFERENCES clinics(id) ON DELETE CASCADE,
    consultation_fee NUMERIC(10, 2) NOT NULL,
    medication_subtotal NUMERIC(10, 2) NOT NULL,
    total_amount NUMERIC(10, 2) NOT NULL,
    currency CHAR(3) NOT NULL DEFAULT 'MYR',
    status VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
    payment_method VARCHAR(20),
    paid_at TIMESTAMPTZ,
    paid_by_user_id UUID REFERENCES app_users(id),
    stripe_checkout_session_id VARCHAR(255),
    stripe_payment_intent_id VARCHAR(255) UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_invoice_amounts CHECK (consultation_fee >= 0 AND medication_subtotal >= 0 AND total_amount >= 0),
    CONSTRAINT chk_invoice_status CHECK (status IN ('UNPAID', 'PAID')),
    CONSTRAINT chk_invoice_payment_method CHECK (payment_method IS NULL OR payment_method IN ('STRIPE', 'COUNTER')),
    CONSTRAINT chk_invoice_paid_fields CHECK (
        (status = 'UNPAID' AND payment_method IS NULL AND paid_at IS NULL)
        OR (status = 'PAID' AND payment_method IS NOT NULL AND paid_at IS NOT NULL)
    )
);

CREATE INDEX idx_invoices_clinic_status ON invoices(clinic_id, status);

-- Existing treatments were billed before invoices existed; give each one an unpaid invoice.
INSERT INTO invoices (id, invoice_number, treatment_id, clinic_id, consultation_fee, medication_subtotal,
                      total_amount, currency, status, created_at, updated_at)
SELECT gen_random_uuid(),
       'INV-' || to_char(t.created_at, 'YYYYMMDD') || '-' || upper(substr(replace(t.id::text, '-', ''), 1, 6)),
       t.id, t.clinic_id, t.consultation_fee, t.medication_subtotal, t.total_amount, 'MYR', 'UNPAID',
       t.created_at, t.updated_at
FROM treatments t;
