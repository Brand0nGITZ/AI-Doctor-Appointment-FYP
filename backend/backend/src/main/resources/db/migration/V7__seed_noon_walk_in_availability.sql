WITH target_clinic AS (
    SELECT id FROM clinics WHERE verification_status = 'VERIFIED' ORDER BY created_at LIMIT 1
)
INSERT INTO appointment_slots (id, clinic_id, slot_date, start_time, end_time, doctor_name, capacity, booked_count,
                               appointment_type, is_available, created_at, updated_at)
SELECT gen_random_uuid(), clinic.id, CURRENT_DATE, TIME '12:15', TIME '12:30', 'Dr. Aisha Rahman', 1, 0,
       'Walk-in consultation', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM target_clinic clinic
WHERE NOT EXISTS (
    SELECT 1 FROM appointment_slots existing
    WHERE existing.clinic_id = clinic.id AND existing.slot_date = CURRENT_DATE
      AND lower(existing.doctor_name) = lower('Dr. Aisha Rahman')
      AND existing.start_time < TIME '12:30' AND existing.end_time > TIME '12:15'
);
