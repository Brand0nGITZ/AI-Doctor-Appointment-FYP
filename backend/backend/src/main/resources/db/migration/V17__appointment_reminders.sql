-- Appointment reminders (portfolio 4.6.3): the patient's reminder preference, the phones
-- registered for Firebase Cloud Messaging, and a delivery log that also prevents duplicates.
ALTER TABLE patients
    ADD COLUMN IF NOT EXISTS appointment_reminders_enabled BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE IF NOT EXISTS patient_devices (
    id UUID PRIMARY KEY,
    patient_id BIGINT NOT NULL REFERENCES patients(patient_id) ON DELETE CASCADE,
    fcm_token VARCHAR(512) NOT NULL UNIQUE,
    platform VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_patient_devices_patient ON patient_devices (patient_id);

-- One row per appointment and reminder type, whatever the outcome.
CREATE TABLE IF NOT EXISTS appointment_reminders (
    id UUID PRIMARY KEY,
    appointment_id UUID NOT NULL REFERENCES appointments(id) ON DELETE CASCADE,
    reminder_type VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    detail VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_appointment_reminder UNIQUE (appointment_id, reminder_type),
    CONSTRAINT chk_reminder_type CHECK (reminder_type IN ('DAY_BEFORE', 'HOUR_BEFORE')),
    CONSTRAINT chk_reminder_status CHECK (status IN ('SENT', 'FAILED', 'SKIPPED'))
);

ALTER TABLE patient_devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE appointment_reminders ENABLE ROW LEVEL SECURITY;
