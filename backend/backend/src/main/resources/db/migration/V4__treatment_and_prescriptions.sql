CREATE TABLE treatments (
    id UUID PRIMARY KEY,
    clinic_id UUID NOT NULL REFERENCES clinics(id) ON DELETE CASCADE,
    patient_reference VARCHAR(40) NOT NULL,
    patient_name VARCHAR(150) NOT NULL,
    doctor_name VARCHAR(150) NOT NULL,
    visit_date DATE NOT NULL,
    diagnosis VARCHAR(300) NOT NULL,
    clinical_notes TEXT,
    consultation_fee NUMERIC(10, 2) NOT NULL DEFAULT 0,
    medication_subtotal NUMERIC(10, 2) NOT NULL DEFAULT 0,
    total_amount NUMERIC(10, 2) NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_treatment_fees CHECK (consultation_fee >= 0 AND medication_subtotal >= 0 AND total_amount >= 0),
    CONSTRAINT chk_treatment_status CHECK (status IN ('COMPLETED'))
);

CREATE TABLE treatment_prescriptions (
    id UUID PRIMARY KEY,
    treatment_id UUID NOT NULL REFERENCES treatments(id) ON DELETE CASCADE,
    medication_code VARCHAR(40) NOT NULL,
    medication_name VARCHAR(150) NOT NULL,
    dosage VARCHAR(150) NOT NULL,
    quantity INTEGER NOT NULL,
    display_order INTEGER NOT NULL DEFAULT 0,
    unit_price NUMERIC(10, 2) NOT NULL,
    line_total NUMERIC(10, 2) NOT NULL,
    CONSTRAINT chk_prescription_quantity CHECK (quantity > 0),
    CONSTRAINT chk_prescription_prices CHECK (unit_price >= 0 AND line_total >= 0)
);

CREATE INDEX idx_treatments_clinic_visit_date ON treatments (clinic_id, visit_date DESC);
CREATE INDEX idx_treatment_prescriptions_treatment ON treatment_prescriptions (treatment_id);

ALTER TABLE treatments ENABLE ROW LEVEL SECURITY;
ALTER TABLE treatment_prescriptions ENABLE ROW LEVEL SECURITY;
