ALTER TABLE appointments
    ADD COLUMN attendance_qr_issued_at TIMESTAMPTZ,
    ADD COLUMN attendance_checked_in_at TIMESTAMPTZ,
    ADD COLUMN attendance_checked_in_by_user_id UUID REFERENCES app_users(id);

CREATE INDEX idx_appointments_attendance_check_in
    ON appointments(clinic_id, appointment_date, attendance_checked_in_at);
