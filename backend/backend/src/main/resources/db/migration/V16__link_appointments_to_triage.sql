-- An online appointment may be booked from a completed AI triage session. The link lets the
-- clinic read the triage result as the source of truth for the visit reason.
ALTER TABLE appointments
    ADD COLUMN IF NOT EXISTS ai_consultation_id BIGINT
        REFERENCES ai_consultations(ai_consultation_id) ON DELETE SET NULL;

-- One triage session can back at most one active appointment. Cancelling releases it so the
-- patient can rebook from the same assessment.
CREATE UNIQUE INDEX IF NOT EXISTS uq_appointments_active_triage
    ON appointments (ai_consultation_id)
    WHERE ai_consultation_id IS NOT NULL AND status <> 'CANCELLED';
