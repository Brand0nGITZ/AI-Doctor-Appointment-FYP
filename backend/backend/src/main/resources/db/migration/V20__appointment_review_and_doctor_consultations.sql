ALTER TABLE doctor_profiles
    ADD COLUMN temporary_password_encrypted TEXT;

ALTER TABLE appointments
    ADD COLUMN review_reason VARCHAR(500),
    ADD COLUMN reviewed_at TIMESTAMPTZ,
    ADD COLUMN reviewed_by_user_id UUID REFERENCES app_users(id);

ALTER TABLE treatments
    ADD COLUMN doctor_staff_id UUID REFERENCES clinic_staff(id),
    ADD COLUMN appointment_id UUID REFERENCES appointments(id);

CREATE UNIQUE INDEX uq_treatments_appointment
    ON treatments(appointment_id)
    WHERE appointment_id IS NOT NULL;
CREATE INDEX idx_treatments_doctor_visit
    ON treatments(doctor_staff_id, visit_date DESC);
CREATE INDEX idx_appointments_clinic_review
    ON appointments(clinic_id, status, appointment_date, start_time);
