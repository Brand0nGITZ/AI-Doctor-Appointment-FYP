-- Weekly lunch breaks, kept apart from operating_hours so older code that reads that text keeps working.
-- Format matches operating_hours, e.g. "Monday: 13:00-14:00; Tuesday: 13:00-14:00".
ALTER TABLE clinics ADD COLUMN IF NOT EXISTS break_hours TEXT;

ALTER TABLE clinic_schedule_exceptions
    ADD COLUMN IF NOT EXISTS break_start TIME,
    ADD COLUMN IF NOT EXISTS break_end TIME,
    ADD CONSTRAINT chk_clinic_schedule_exception_break CHECK (
        (break_start IS NULL AND break_end IS NULL)
        OR (is_open AND break_start < break_end AND break_start > start_time AND break_end < end_time)
    );
