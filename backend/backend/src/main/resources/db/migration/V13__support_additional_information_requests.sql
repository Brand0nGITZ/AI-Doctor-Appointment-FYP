ALTER TABLE clinics DROP CONSTRAINT IF EXISTS clinics_verification_status_check;
ALTER TABLE clinics ADD CONSTRAINT clinics_verification_status_check
    CHECK (verification_status IN ('PENDING', 'ADDITIONAL_INFO', 'VERIFIED', 'REJECTED'));
