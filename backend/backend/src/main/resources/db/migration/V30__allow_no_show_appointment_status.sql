ALTER TABLE appointments
    DROP CONSTRAINT chk_appointment_status,
    ADD CONSTRAINT chk_appointment_status
        CHECK (status IN (
            'PENDING_REVIEW',
            'WAITING',
            'REJECTED',
            'IN_CONSULTATION',
            'COMPLETED',
            'CANCELLED',
            'NO_SHOW'
        ));
