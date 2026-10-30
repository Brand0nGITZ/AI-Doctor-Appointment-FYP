CREATE INDEX idx_appointments_reviewed_by
    ON appointments (reviewed_by_user_id)
    WHERE reviewed_by_user_id IS NOT NULL;
