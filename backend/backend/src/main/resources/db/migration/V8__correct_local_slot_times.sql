-- TIME columns represent clinic wall-clock time. Earlier JDBC UTC coercion shifted
-- UI-created Malaysian slots by the historical +07:30 offset used at the SQL TIME epoch.
UPDATE appointment_slots
SET start_time = start_time + INTERVAL '7 hours 30 minutes',
    end_time = end_time + INTERVAL '7 hours 30 minutes',
    updated_at = CURRENT_TIMESTAMP
WHERE created_at < (
    SELECT installed_on FROM flyway_schema_history WHERE version = '5' AND success = TRUE LIMIT 1
);
