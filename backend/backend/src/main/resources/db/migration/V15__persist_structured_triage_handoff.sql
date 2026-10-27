ALTER TABLE ai_consultations
    ADD COLUMN IF NOT EXISTS assessment_snapshot TEXT,
    ADD COLUMN IF NOT EXISTS triage_rationale VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS ai_model VARCHAR(100),
    ADD COLUMN IF NOT EXISTS prompt_version VARCHAR(60);
