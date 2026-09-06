ALTER TABLE ai_consultations
    ADD COLUMN IF NOT EXISTS urgency_level VARCHAR(20),
    ADD COLUMN IF NOT EXISTS symptom_summary VARCHAR(500),
    ADD COLUMN IF NOT EXISTS suggested_action VARCHAR(500),
    ADD COLUMN IF NOT EXISTS specialist VARCHAR(100);
