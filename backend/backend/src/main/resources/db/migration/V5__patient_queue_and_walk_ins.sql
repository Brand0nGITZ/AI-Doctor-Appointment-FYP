CREATE TABLE clinic_patients (
    id UUID PRIMARY KEY,
    clinic_id UUID NOT NULL REFERENCES clinics(id) ON DELETE CASCADE,
    patient_id BIGINT REFERENCES patients(patient_id) ON DELETE SET NULL,
    patient_reference VARCHAR(40) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    phone VARCHAR(30) NOT NULL,
    ic_number VARCHAR(14) NOT NULL,
    date_of_birth DATE,
    gender VARCHAR(20),
    emergency_contact VARCHAR(30),
    known_allergies TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_clinic_patient_reference UNIQUE (clinic_id, patient_reference),
    CONSTRAINT uq_clinic_patient_ic UNIQUE (clinic_id, ic_number),
    CONSTRAINT chk_clinic_patient_ic CHECK (ic_number ~ '^[0-9]{6}-[0-9]{2}-[0-9]{4}$'),
    CONSTRAINT chk_clinic_patient_gender CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE', 'OTHER', 'PREFER_NOT_TO_SAY'))
);

CREATE TABLE appointments (
    id UUID PRIMARY KEY,
    clinic_id UUID NOT NULL REFERENCES clinics(id) ON DELETE CASCADE,
    clinic_patient_id UUID NOT NULL REFERENCES clinic_patients(id) ON DELETE RESTRICT,
    slot_id UUID REFERENCES appointment_slots(id) ON DELETE SET NULL,
    doctor_name VARCHAR(150) NOT NULL,
    appointment_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    booking_source VARCHAR(20) NOT NULL,
    visit_reason VARCHAR(500) NOT NULL,
    queue_number INTEGER NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'WAITING',
    arrival_time TIMESTAMPTZ,
    consultation_started_at TIMESTAMPTZ,
    consultation_completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_appointment_time CHECK (end_time > start_time),
    CONSTRAINT chk_booking_source CHECK (booking_source IN ('ONLINE', 'WALK_IN')),
    CONSTRAINT chk_appointment_status CHECK (status IN ('WAITING', 'IN_CONSULTATION', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT chk_queue_number CHECK (queue_number > 0)
);

CREATE INDEX idx_clinic_patients_clinic_name ON clinic_patients (clinic_id, full_name);
CREATE INDEX idx_appointments_clinic_day ON appointments (clinic_id, appointment_date, start_time);
CREATE INDEX idx_appointments_doctor_day ON appointments (clinic_id, doctor_name, appointment_date, start_time);
CREATE INDEX idx_appointments_slot ON appointments (slot_id);

ALTER TABLE clinic_patients ENABLE ROW LEVEL SECURITY;
ALTER TABLE appointments ENABLE ROW LEVEL SECURITY;

WITH target_clinic AS (
    SELECT id FROM clinics WHERE verification_status = 'VERIFIED' ORDER BY created_at LIMIT 1
), demo_patients(reference, full_name, phone, ic_number, date_of_birth, gender, emergency_contact, allergies) AS (
    VALUES
        ('PT-DEMO-101', 'Alicia Tan', '+60123451001', '900101-14-1001', DATE '1990-01-01', 'FEMALE', '+60198761001', 'Penicillin'),
        ('PT-DEMO-102', 'Harith Iskandar', '+60123451002', '850515-10-2002', DATE '1985-05-15', 'MALE', '+60198761002', NULL),
        ('PT-DEMO-103', 'Mei Ling', '+60123451003', '950820-08-3003', DATE '1995-08-20', 'FEMALE', '+60198761003', 'Ibuprofen')
)
INSERT INTO clinic_patients (id, clinic_id, patient_reference, full_name, phone, ic_number, date_of_birth, gender,
                             emergency_contact, known_allergies, created_at, updated_at)
SELECT gen_random_uuid(), clinic.id, patient.reference, patient.full_name, patient.phone, patient.ic_number,
       patient.date_of_birth, patient.gender, patient.emergency_contact, patient.allergies, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM target_clinic clinic CROSS JOIN demo_patients patient
ON CONFLICT (clinic_id, patient_reference) DO NOTHING;

WITH target_clinic AS (
    SELECT id FROM clinics WHERE verification_status = 'VERIFIED' ORDER BY created_at LIMIT 1
), demo_slots(doctor_name, start_time, end_time, appointment_type) AS (
    VALUES
        ('Dr. Nur Izzati', TIME '10:00', TIME '10:15', 'General consultation'),
        ('Dr. Nur Izzati', TIME '11:00', TIME '11:30', 'Follow-up'),
        ('Dr. Daniel Lee', TIME '12:00', TIME '12:15', 'Walk-in consultation')
)
INSERT INTO appointment_slots (id, clinic_id, slot_date, start_time, end_time, doctor_name, capacity, booked_count,
                               appointment_type, is_available, created_at, updated_at)
SELECT gen_random_uuid(), clinic.id, CURRENT_DATE, demo.start_time, demo.end_time, demo.doctor_name, 1, 1,
       demo.appointment_type, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM target_clinic clinic CROSS JOIN demo_slots demo
WHERE NOT EXISTS (
    SELECT 1 FROM appointment_slots existing
    WHERE existing.clinic_id = clinic.id AND existing.slot_date = CURRENT_DATE
      AND lower(existing.doctor_name) = lower(demo.doctor_name)
      AND existing.start_time < demo.end_time AND existing.end_time > demo.start_time
);

WITH target_clinic AS (
    SELECT id FROM clinics WHERE verification_status = 'VERIFIED' ORDER BY created_at LIMIT 1
), demo_appointments(reference, doctor_name, start_time, end_time, source, reason, queue_number) AS (
    VALUES
        ('PT-DEMO-101', 'Dr. Nur Izzati', TIME '10:00', TIME '10:15', 'ONLINE', 'Fever and sore throat', 1),
        ('PT-DEMO-102', 'Dr. Nur Izzati', TIME '11:00', TIME '11:30', 'ONLINE', 'Follow-up consultation', 2),
        ('PT-DEMO-103', 'Dr. Daniel Lee', TIME '12:00', TIME '12:15', 'WALK_IN', 'Headache and fatigue', 3)
)
INSERT INTO appointments (id, clinic_id, clinic_patient_id, slot_id, doctor_name, appointment_date, start_time,
                          end_time, booking_source, visit_reason, queue_number, status, arrival_time, created_at, updated_at)
SELECT gen_random_uuid(), clinic.id, patient.id, slot.id, demo.doctor_name, CURRENT_DATE, demo.start_time,
       demo.end_time, demo.source, demo.reason, demo.queue_number, 'WAITING',
       CASE WHEN demo.source = 'WALK_IN' THEN CURRENT_TIMESTAMP ELSE NULL END, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM target_clinic clinic
JOIN demo_appointments demo ON TRUE
JOIN clinic_patients patient ON patient.clinic_id = clinic.id AND patient.patient_reference = demo.reference
JOIN appointment_slots slot ON slot.clinic_id = clinic.id AND slot.slot_date = CURRENT_DATE
    AND lower(slot.doctor_name) = lower(demo.doctor_name) AND slot.start_time = demo.start_time
WHERE NOT EXISTS (
    SELECT 1 FROM appointments existing
    WHERE existing.clinic_id = clinic.id AND existing.appointment_date = CURRENT_DATE
      AND existing.clinic_patient_id = patient.id AND existing.start_time = demo.start_time
);
