CREATE TABLE IF NOT EXISTS ai_consultations (
    ai_consultation_id BIGSERIAL PRIMARY KEY,
    patient_id BIGINT NOT NULL REFERENCES patients(patient_id) ON DELETE CASCADE,
    consultation_status VARCHAR(30) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    urgency_level VARCHAR(20),
    symptom_summary VARCHAR(500),
    suggested_action VARCHAR(500),
    specialist VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_ai_consultations_patient
    ON ai_consultations (patient_id, started_at DESC);

CREATE TABLE IF NOT EXISTS ai_consultation_messages (
    message_id BIGSERIAL PRIMARY KEY,
    ai_consultation_id BIGINT NOT NULL REFERENCES ai_consultations(ai_consultation_id) ON DELETE CASCADE,
    sender_type VARCHAR(20) NOT NULL,
    message_text VARCHAR(4000) NOT NULL,
    sequence_number INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_ai_consultation_message_sequence UNIQUE (ai_consultation_id, sequence_number)
);

CREATE INDEX IF NOT EXISTS idx_ai_consultation_messages_consultation
    ON ai_consultation_messages (ai_consultation_id, sequence_number);

ALTER TABLE ai_consultations ENABLE ROW LEVEL SECURITY;
ALTER TABLE ai_consultation_messages ENABLE ROW LEVEL SECURITY;
