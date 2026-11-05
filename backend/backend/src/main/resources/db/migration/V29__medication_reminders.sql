-- Medication reminders (P-FR18): one row per scheduled dose, created once the invoice is paid.
ALTER TABLE patients
    ADD COLUMN IF NOT EXISTS medication_reminders_enabled BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE IF NOT EXISTS medication_doses (
    id UUID PRIMARY KEY,
    prescription_id UUID NOT NULL REFERENCES treatment_prescriptions(id) ON DELETE CASCADE,
    patient_id BIGINT NOT NULL REFERENCES patients(patient_id) ON DELETE CASCADE,
    dose_number INTEGER NOT NULL,
    due_at TIMESTAMPTZ NOT NULL,
    remind_at TIMESTAMPTZ,
    taken_at TIMESTAMPTZ,
    delivery_status VARCHAR(20),
    delivery_detail VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_medication_dose UNIQUE (prescription_id, dose_number),
    CONSTRAINT chk_medication_delivery_status CHECK (delivery_status IN ('SENT', 'FAILED', 'SKIPPED'))
);

CREATE INDEX IF NOT EXISTS idx_medication_doses_patient_due ON medication_doses (patient_id, due_at);
CREATE INDEX IF NOT EXISTS idx_medication_doses_remind_at ON medication_doses (remind_at) WHERE remind_at IS NOT NULL;

ALTER TABLE medication_doses ENABLE ROW LEVEL SECURITY;
