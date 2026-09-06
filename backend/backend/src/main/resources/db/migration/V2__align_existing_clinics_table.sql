ALTER TABLE clinics ADD COLUMN IF NOT EXISTS registration_no VARCHAR(80);
ALTER TABLE clinics ADD COLUMN IF NOT EXISTS phone VARCHAR(30);
ALTER TABLE clinics ADD COLUMN IF NOT EXISTS email VARCHAR(255);
ALTER TABLE clinics ADD COLUMN IF NOT EXISTS timezone VARCHAR(50) NOT NULL DEFAULT 'Asia/Kuala_Lumpur';
ALTER TABLE clinics ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT TRUE;

-- These columns belong to the earlier Supabase prototype. Keep them for
-- compatibility, but do not require them for Firebase-backed clinic records.
ALTER TABLE clinics ADD COLUMN IF NOT EXISTS owner_id UUID;
ALTER TABLE clinics ADD COLUMN IF NOT EXISTS registration_number TEXT;
ALTER TABLE clinics ADD COLUMN IF NOT EXISTS specialization TEXT;
ALTER TABLE clinics ALTER COLUMN owner_id DROP NOT NULL;
ALTER TABLE clinics ALTER COLUMN registration_number DROP NOT NULL;
ALTER TABLE clinics ALTER COLUMN specialization DROP NOT NULL;

UPDATE clinics
SET registration_no = registration_number
WHERE registration_no IS NULL AND registration_number IS NOT NULL;

ALTER TABLE clinics ALTER COLUMN registration_no SET NOT NULL;
ALTER TABLE clinics ALTER COLUMN phone SET NOT NULL;
ALTER TABLE clinics ALTER COLUMN email SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_clinics_registration_no
    ON clinics(registration_no);

ALTER TABLE clinics DROP CONSTRAINT IF EXISTS clinics_verification_status_check;
ALTER TABLE clinics ADD CONSTRAINT clinics_verification_status_check
    CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED'));
