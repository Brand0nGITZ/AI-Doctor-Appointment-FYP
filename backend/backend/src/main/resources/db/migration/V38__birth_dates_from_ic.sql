-- Patients who signed up in the app were stored with only an IC number. Fill in the birth date the IC holds, so the
-- AI symptom check knows their age. Same rule as sign-up: a two-digit year after this year's is the 1900s
-- (27 is 1927), the rest the 2000s (07 is 2007). An IC whose date is not real is left empty.
DO $$
DECLARE
    rec RECORD;
    yy INT;
BEGIN
    FOR rec IN SELECT DISTINCT 'patients' AS tbl, ic_number FROM patients
               WHERE date_of_birth IS NULL AND ic_number ~ '^[0-9]{6}-[0-9]{2}-[0-9]{4}$'
               UNION
               SELECT DISTINCT 'clinic_patients', ic_number FROM clinic_patients
               WHERE date_of_birth IS NULL AND ic_number ~ '^[0-9]{6}-[0-9]{2}-[0-9]{4}$'
    LOOP
        yy := substr(rec.ic_number, 1, 2)::int;
        BEGIN
            EXECUTE format('UPDATE %I SET date_of_birth = $1 WHERE ic_number = $2 AND date_of_birth IS NULL', rec.tbl)
                USING make_date(CASE WHEN yy > extract(year FROM current_date)::int % 100 THEN 1900 ELSE 2000 END + yy,
                                substr(rec.ic_number, 3, 2)::int, substr(rec.ic_number, 5, 2)::int),
                      rec.ic_number;
        EXCEPTION WHEN data_exception THEN
            NULL;
        END;
    END LOOP;
END $$;
