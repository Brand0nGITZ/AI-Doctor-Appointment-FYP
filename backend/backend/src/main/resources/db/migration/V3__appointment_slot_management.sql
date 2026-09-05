CREATE TABLE IF NOT EXISTS appointment_slots (
    id UUID PRIMARY KEY,
    clinic_id UUID NOT NULL REFERENCES clinics(id) ON DELETE CASCADE,
    slot_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    doctor_name VARCHAR(150) NOT NULL,
    capacity INTEGER NOT NULL DEFAULT 1,
    booked_count INTEGER NOT NULL DEFAULT 0,
    appointment_type VARCHAR(100) NOT NULL,
    is_available BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_slot_time_range CHECK (end_time > start_time),
    CONSTRAINT chk_slot_capacity CHECK (capacity > 0),
    CONSTRAINT chk_slot_bookings CHECK (booked_count >= 0 AND booked_count <= capacity)
);

CREATE INDEX IF NOT EXISTS idx_appointment_slots_clinic_date
    ON appointment_slots (clinic_id, slot_date, start_time);

ALTER TABLE appointment_slots ENABLE ROW LEVEL SECURITY;
