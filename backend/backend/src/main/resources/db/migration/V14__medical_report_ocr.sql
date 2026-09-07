CREATE TABLE IF NOT EXISTS medical_reports (
    id UUID PRIMARY KEY,
    patient_id BIGINT NOT NULL REFERENCES patients(patient_id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    provider VARCHAR(200) NOT NULL,
    report_date DATE NOT NULL,
    category VARCHAR(40) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(80) NOT NULL,
    file_size BIGINT NOT NULL,
    object_path TEXT NOT NULL UNIQUE,
    processing_status VARCHAR(20) NOT NULL,
    extracted_text TEXT,
    extracted_data TEXT,
    error_message VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_medical_reports_patient_date
    ON medical_reports (patient_id, report_date DESC, created_at DESC);

ALTER TABLE medical_reports ENABLE ROW LEVEL SECURITY;
