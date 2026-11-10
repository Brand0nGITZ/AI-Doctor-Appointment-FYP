-- Clinic registration: the owner or person in charge is recorded directly, and the system's own reading of the
-- uploaded SSM certificate and practice licence is kept so administrators see why an application passed or was held.
-- V34 is left free for a teammate's migration; flyway out-of-order is enabled so it still applies later.
ALTER TABLE clinics
    ADD COLUMN owner_name VARCHAR(150),
    ADD COLUMN owner_email VARCHAR(255),
    ADD COLUMN owner_phone VARCHAR(30),
    ADD COLUMN auto_check_status VARCHAR(20),
    ADD COLUMN auto_check_notes TEXT,
    ADD COLUMN ssm_details TEXT,
    ADD COLUMN auto_checked_at TIMESTAMPTZ;

ALTER TABLE clinics ADD CONSTRAINT clinics_auto_check_status_check
    CHECK (auto_check_status IS NULL OR auto_check_status IN ('RUNNING', 'PASSED', 'FAILED', 'UNAVAILABLE'));
