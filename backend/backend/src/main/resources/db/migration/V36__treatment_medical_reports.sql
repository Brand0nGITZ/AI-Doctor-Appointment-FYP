-- IMP-24: the treating doctor writes a formal medical report for a visit before its insurance claim can be downloaded.
CREATE TABLE treatment_medical_reports (
    id UUID PRIMARY KEY,
    treatment_id UUID NOT NULL UNIQUE REFERENCES treatments(id) ON DELETE CASCADE,
    symptoms TEXT NOT NULL,
    diagnosis VARCHAR(300) NOT NULL,
    treatment_reasons TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
