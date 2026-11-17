# CareLink API

The Spring Boot backend serves both the Flutter patient app and the React clinic web. This list matches the controllers in `backend/backend/src/main/java/com/careLink/backend` as of 2026-11-11.

## Basics

- Local base URL: `http://localhost:8080`. The Android emulator reaches it at `http://10.0.2.2:8080`.
- Every endpoint except the Stripe webhook and the payment return page needs `Authorization: Bearer <Firebase ID token>`.
- The backend checks the caller's role (patient, clinic staff, doctor, admin) and clinic on every request.
- All Gemini calls happen in the backend. Neither client ever receives the Gemini key or the Supabase service-role key.
- Errors use one shape:

```json
{
  "timestamp": "2026-11-11T09:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "What went wrong, in words the user can read.",
  "path": "/api/v1/patient-booking/appointments",
  "validationErrors": { "field": "Why it was refused" }
}
```

`validationErrors` is only present when a form field was refused.

## Patient app

### Account

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/api/v1/auth/register` | Save a new Firebase patient's profile |
| GET | `/api/v1/auth/me` | Read the patient's profile |
| PATCH | `/api/v1/auth/me` | Update the patient's name and phone |

Firebase handles passwords, sign-in and password reset. Passwords never reach the backend.

### Symptom check (AI triage)

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/v1/triage/chats` | List the patient's past symptom checks |
| POST | `/api/v1/triage/chats` | Start a symptom check |
| GET | `/api/v1/triage/chats/{sessionId}` | Read one symptom check |
| POST | `/api/v1/triage/chats/{sessionId}/messages/stream` | Send a message; the reply streams back |
| GET | `/api/v1/triage/chats/{sessionId}/summary` | Urgency and suggested specialty |

### Booking

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/v1/patient-booking/doctors` | Doctors with free slots, matched to the symptom check when given |
| GET | `/api/v1/patient-booking/doctors/{doctorId}/slots` | A doctor's free slots |
| GET | `/api/v1/patient-booking/appointments` | The patient's appointments |
| POST | `/api/v1/patient-booking/appointments` | Book a slot. Bookings are confirmed straight away |
| GET | `/api/v1/patient-booking/appointments/{appointmentId}` | One appointment, with its check-in QR and, after check-in, the wait estimate |
| PATCH | `/api/v1/patient-booking/appointments/{appointmentId}/reschedule` | Move to another slot |
| PATCH | `/api/v1/patient-booking/appointments/{appointmentId}/cancel` | Cancel |

### Reminders and medication

| Method | Path | Purpose |
| --- | --- | --- |
| PUT | `/api/v1/notifications/device` | Register the phone for push notifications |
| DELETE | `/api/v1/notifications/device` | Stop push notifications on sign-out |
| GET | `/api/v1/notifications/preferences` | Read reminder settings |
| PUT | `/api/v1/notifications/preferences` | Turn appointment reminders on or off |
| GET | `/api/v1/patient-medications/today` | Today's medicine doses |
| POST | `/api/v1/patient-medications/doses/{doseId}/taken` | Mark a dose as taken |
| POST | `/api/v1/patient-medications/snooze` | Snooze a medicine reminder |

### Payments

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/v1/payments/invoices` | The patient's invoices |
| GET | `/api/v1/payments/invoices/{invoiceId}` | One invoice |
| POST | `/api/v1/payments/invoices/{invoiceId}/checkout` | Start a Stripe card payment |
| GET | `/api/v1/payments/invoices/{invoiceId}/insurance-claim` | Insurance claim PDF for a paid invoice |
| POST | `/api/v1/payments/stripe/webhook` | Stripe confirms a payment (signed by Stripe, no login) |
| GET | `/payments/return` | Page Stripe returns to after paying (no login) |

### Medical records

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/v1/records` | The patient's uploaded reports |
| POST | `/api/v1/records` | Upload a PDF, JPEG or PNG report (up to 10 MB); text is read by the OCR service |
| GET | `/api/v1/records/{id}` | One report with its extracted values |
| PATCH | `/api/v1/records/{id}` | Edit the report's details |
| PATCH | `/api/v1/records/{id}/values` | Correct extracted lab values |
| DELETE | `/api/v1/records/{id}` | Delete a report |

## Clinic web

### Clinic account

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/api/clinic-registration` | Register a clinic with its documents |
| POST | `/api/clinic-registration/ssm-extract` | Read the SSM certificate to fill in the form |
| PUT | `/api/clinic-registration/documents` | Resubmit after more documents are asked for |
| GET | `/api/clinics/me` | The signed-in staff member's clinic |
| PATCH | `/api/clinics/me` | Update the clinic profile |
| GET | `/api/clinics/application-status` | Registration review status |
| POST | `/api/account/complete-password-change` | A doctor replaces their temporary password |

### Doctors

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/clinic/doctors` | The clinic's doctors |
| POST | `/api/clinic/doctors` | Add a doctor |
| POST | `/api/clinic/doctors/mmc-verification` | Check a doctor against the MMC register |
| POST | `/api/clinic/doctors/{staffId}/temporary-password/reset` | Issue a new temporary password |

### Slots, queue and check-in

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/clinic-slots` | Slots in a date range |
| POST | `/api/clinic-slots` | Add a slot |
| POST | `/api/clinic-slots/batch` | Add many slots at once |
| PUT | `/api/clinic-slots/{slotId}` | Change a slot |
| DELETE | `/api/clinic-slots/{slotId}` | Delete an unbooked slot |
| GET | `/api/clinic-schedule-exceptions` | Closed days and changed hours |
| PUT | `/api/clinic-schedule-exceptions/{date}` | Close a day or change its hours |
| DELETE | `/api/clinic-schedule-exceptions/{date}` | Undo a closed day |
| GET | `/api/appointments` | The appointment queue |
| GET | `/api/appointments/walk-in-options` | Doctors and times free for a walk-in |
| POST | `/api/appointments/walk-ins` | Register a walk-in patient |
| PATCH | `/api/appointments/{appointmentId}/cancel` | Cancel a booking (online bookings: at least 1 hour before) |
| POST | `/api/attendance/check-in` | Check a patient in from their QR or backup code |

### Doctor

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/doctor-dashboard/summary` | The doctor's queue for today |
| POST | `/api/doctor-dashboard/appointments/{appointmentId}/start` | Start a consultation |
| GET | `/api/doctor-consultations/{appointmentId}/medical-reports` | The patient's shared reports |
| GET | `/api/doctor-consultations/{appointmentId}/medical-reports/{reportId}/file` | Open a report's original file |

### Treatments, billing and analytics

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/treatments` | Treatment records |
| POST | `/api/treatments` | Record a treatment and create its invoice |
| PUT | `/api/treatments/{id}` | Edit a treatment |
| DELETE | `/api/treatments/{id}` | Delete a treatment |
| GET | `/api/treatments/catalog` | Medicines and services with prices |
| GET | `/api/invoices` | The clinic's invoices |
| PATCH | `/api/invoices/{invoiceId}/counter-payment` | Record a payment made at the counter |
| GET | `/api/analytics` | Clinic reports and charts |

## Admin

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/v1/admin/me` | Confirm the signed-in user is an admin |
| GET | `/api/v1/admin/clinic-applications` | Clinic registrations to review |
| GET | `/api/v1/admin/clinic-applications/{clinicId}` | One registration with its document checks |
| GET | `/api/v1/admin/clinic-applications/{clinicId}/credential` | Open an uploaded document |
| PATCH | `/api/v1/admin/clinic-applications/{clinicId}/decision` | Approve, reject or ask for more documents |
