-- The doctor can type the medicine reminder times instead of the usual ones (8 AM, 2 PM, 8 PM, 9 PM), for example
-- "09:30,21:30". Empty means the usual times for the dosage.
ALTER TABLE treatment_prescriptions ADD COLUMN IF NOT EXISTS reminder_times VARCHAR(40);
