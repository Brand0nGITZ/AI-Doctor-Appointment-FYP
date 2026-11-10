-- Map position of each clinic, looked up from its address, so patients can see how far away it is.
ALTER TABLE clinics ADD COLUMN IF NOT EXISTS latitude DOUBLE PRECISION;
ALTER TABLE clinics ADD COLUMN IF NOT EXISTS longitude DOUBLE PRECISION;
