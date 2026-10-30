ALTER TABLE doctor_profiles
    ADD COLUMN registration_type VARCHAR(20) NOT NULL DEFAULT 'FULL',
    ADD COLUMN mmc_verification_status VARCHAR(30) NOT NULL DEFAULT 'LEGACY_UNVERIFIED',
    ADD COLUMN mmc_registered_name VARCHAR(150),
    ADD COLUMN mmc_qualification VARCHAR(255),
    ADD COLUMN mmc_graduated_from VARCHAR(255),
    ADD COLUMN mmc_latest_apc_year INTEGER,
    ADD COLUMN mmc_principal_place_of_practice VARCHAR(500),
    ADD COLUMN mmc_source_url VARCHAR(500),
    ADD COLUMN mmc_verified_at TIMESTAMPTZ;

ALTER TABLE doctor_profiles
    ADD CONSTRAINT ck_doctor_registration_type
        CHECK (registration_type IN ('FULL', 'PROVISIONAL', 'TPC')),
    ADD CONSTRAINT ck_doctor_mmc_verification_status
        CHECK (mmc_verification_status IN ('VERIFIED', 'LEGACY_UNVERIFIED'));
