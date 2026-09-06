INSERT INTO patients (ic_number, date_of_birth, gender, emergency_contact, known_allergies,
                      account_status, created_at, updated_at)
SELECT DISTINCT ON (clinic_patient.ic_number)
       clinic_patient.ic_number, clinic_patient.date_of_birth, clinic_patient.gender,
       clinic_patient.emergency_contact, clinic_patient.known_allergies,
       'ACTIVE', clinic_patient.created_at, clinic_patient.updated_at
FROM clinic_patients clinic_patient
WHERE NOT EXISTS (
    SELECT 1 FROM patients patient WHERE patient.ic_number = clinic_patient.ic_number
)
ORDER BY clinic_patient.ic_number, clinic_patient.updated_at DESC
ON CONFLICT (ic_number) DO NOTHING;

UPDATE clinic_patients clinic_patient
SET patient_id = patient.patient_id
FROM patients patient
WHERE clinic_patient.patient_id IS NULL
  AND patient.ic_number = clinic_patient.ic_number;
