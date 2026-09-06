CREATE INDEX idx_appointments_clinic_patient ON appointments (clinic_patient_id);
CREATE INDEX idx_clinic_patients_linked_patient ON clinic_patients (patient_id) WHERE patient_id IS NOT NULL;
