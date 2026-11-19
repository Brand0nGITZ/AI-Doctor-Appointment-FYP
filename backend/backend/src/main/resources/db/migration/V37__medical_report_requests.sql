-- CLI-142: a patient asks the treating doctor for a visit's medical report; the doctor has 14 days from this time.
-- One request per visit, never cancelled; it counts as done once the visit has a medical report.
ALTER TABLE treatments ADD COLUMN medical_report_requested_at TIMESTAMPTZ;
