ALTER TABLE app_users
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN password_changed_at TIMESTAMPTZ;

CREATE TABLE doctor_profiles (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES app_users(id),
    registration_number VARCHAR(100) NOT NULL,
    speciality VARCHAR(150) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX uq_doctor_registration_number_ci
    ON doctor_profiles (LOWER(registration_number));

ALTER TABLE appointment_slots
    ADD COLUMN doctor_staff_id UUID REFERENCES clinic_staff(id);
ALTER TABLE appointments
    ADD COLUMN doctor_staff_id UUID REFERENCES clinic_staff(id);

CREATE INDEX idx_slots_doctor_date ON appointment_slots(doctor_staff_id, slot_date, start_time);
CREATE INDEX idx_appointments_doctor_date ON appointments(doctor_staff_id, appointment_date, start_time);

ALTER TABLE doctor_profiles ENABLE ROW LEVEL SECURITY;
