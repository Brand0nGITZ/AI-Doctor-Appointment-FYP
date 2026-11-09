-- Online bookings no longer need clinic approval: an open slot is confirmed when booked.
-- Upcoming requests still waiting for review are confirmed now and get their attendance QR.
-- Requests whose time has already passed are left as they were.
UPDATE appointments
SET status = 'WAITING',
    attendance_qr_issued_at = now(),
    reviewed_at = now(),
    updated_at = now()
WHERE status = 'PENDING_REVIEW'
  AND booking_source = 'ONLINE'
  AND (appointment_date + end_time) > (now() AT TIME ZONE 'Asia/Kuala_Lumpur');
