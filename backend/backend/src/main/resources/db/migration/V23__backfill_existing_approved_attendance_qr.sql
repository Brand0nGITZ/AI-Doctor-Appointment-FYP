UPDATE appointments
SET attendance_qr_issued_at = COALESCE(reviewed_at, updated_at)
WHERE booking_source = 'ONLINE'
  AND status IN ('WAITING', 'IN_CONSULTATION')
  AND attendance_qr_issued_at IS NULL;
