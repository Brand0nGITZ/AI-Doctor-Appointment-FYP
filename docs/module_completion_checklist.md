# UI and CRUD completion checklist

## Identity implementation update (2026-09-05)

Patient registration/login, profile read/edit, guarded routes and session handling now have implementations and local tests. A clinic registration/login/onboarding starter is available through Spring Boot at `/clinic/index.html`. The initial schema and RLS are locally tested. See [identity_setup.md](identity_setup.md) for setup and live acceptance checks.

Hosted Supabase application and end-to-end persistence remain unverified until the publishable key is configured and the migration is applied. Checkboxes below are intentionally not completed. The baseline tables describe the pre-implementation audit, not the latest code. Clinic document upload, admin approval, and the remaining patient-module features are still outstanding.

Schema update: `patients`, `ai_consultations`, `ai_consultation_messages`, and `triage_results` are defined in the second migration with ownership-based RLS. Malaysian IC input now requires `YYMMDD-SS-NNNN`. The schema is locally simulated, but chatbot persistence is not yet connected to the Flutter/backend request flow.

Baseline: 2026-09-05. Source/code inspection only; no runtime, visual UI, or remote database verification performed.

## Sources and interpretation

- Patient: `Yap Jin Kai Project I Portfolio .docx.pdf`, section 1.4.2 (PDF pages 13-14), section 3.4.1 (PDF pages 53-56).
- Clinic: `fyp report template.docx.pdf`, Chan Yi Lynn's report, section 1.4.2 (PDF pages 16-18), section 3.4.1 (PDF pages 51-53).
- P-FR and C-FR prefix the original requirement numbers to avoid collisions between reports.
- This is an implementation checklist derived from the reports, not an assertion that they contain a separate checklist.
- Partial = prototype/source exists, not complete. Missing = not found in this workspace. Unverified = partner implementation unavailable here.
- All boxes remain unchecked until supported by working, tested implementation. An existing screen does not prove CRUD works.
- Supabase has no tables according to the user; its remote state was not inspected.

## Definition of done for each module

- [ ] All required screens and navigation exist, including validation, loading, empty, error, success and applicable confirmation states.
- [ ] Applicable create/read/update/delete operations use the shared backend and persist across reloads/restarts.
- [ ] Backend validates inputs, identity, ownership, role and clinic boundaries; hiding buttons is not authorization.
- [ ] Database schema changes are versioned and reviewed, with foreign keys and relevant constraints.
- [ ] Both clients observe the same saved data where the workflow is shared.
- [ ] Success, invalid input, unauthorized access and relevant conflict scenarios are tested with synthetic data.
- [ ] Evidence and remaining external integrations are recorded separately.

CRUD is not four buttons on every resource. Cancel appointments rather than deleting history; restrict deletion of booked slots; preserve finalized treatment and payment records. AI, OCR, push delivery, live events and payment verification are separate integration requirements and must not be labelled complete because mock UI works.

## Ten-module baseline

| Module | Owner | UI baseline | Persistent CRUD baseline |
| --- | --- | --- | --- |
| Patient registration and authentication | Yap Jin Kai | Partial: login/register screens | Missing: mock login; register only navigates back |
| Symptom chatbot | Yap Jin Kai | Partial: chat screen and HTTP service | Missing session/history persistence; AI request path exists, runtime unverified |
| Appointment booking and management | Yap Jin Kai | Partial: hardcoded doctor card | Missing: booking button has no action |
| Notification and reminder | Yap Jin Kai | Missing dedicated screens | Missing |
| Payment | Yap Jin Kai | Partial: static invoice/document screen | Missing: payment/document actions are empty |
| Clinic registration and authentication | Chan Yi Lynn | Unverified | Unverified |
| Clinic analytics and reporting | Chan Yi Lynn | Unverified | Unverified |
| Slot management and appointment | Chan Yi Lynn | Unverified | Unverified |
| Treatment | Chan Yi Lynn | Unverified | Unverified |
| OCR medical record tracking and comparison | Chan Yi Lynn | Unverified | Unverified |

No clinic web application source was found in the inspected workspace. Unverified does not mean your partner has not implemented it.

## Patient requirements

### P1. Registration and authentication

- [ ] P-FR01: Registration form creates a patient account and linked profile. Current form does not submit or save.
- [ ] P-FR02: Real credential login and authenticated session. Current service accepts one hardcoded account and stores a mock token.
- [ ] P-FR03: Required-field and format validation during registration, on both client and server. Current registration uses plain TextFields without validators.
- [ ] P-FR04: Upload, list, view and manage historical records/test results with private file access.
- [ ] P-FR05: Display a dynamic QR payload bound to the active appointment; validate expiry, ownership and replay rules at check-in.
- [ ] P-SCOPE01: View/edit personal details, contact number, emergency contacts and allergies (section 1.4.2).
- [ ] Integration acceptance: logout/session expiry and protected routes work; patients cannot access another patient's profile or records.

Suggested UI inventory: registration, login, profile view/edit, medical record list/upload/detail/manage, appointment QR. Account deletion is not explicitly required by these FRs; agree its policy rather than adding destructive behavior by default.

### P2. Symptom chatbot

- [x] P-FR06: Start and persist a new symptom consultation session.
- [x] P-FR07: Process symptoms and return a Decision Tree triage classification with deterministic emergency overrides. Clinical-rule validation remains part of evaluation, not implementation completeness.
- [x] P-FR08: Chronological saved session list and conversation detail.
- [x] P-FR09: Display structured next steps and an appointment-booking CTA corresponding to the triage result.
- [x] Persistence: save Firebase-linked session ownership, messages, timestamps and structured result; reopening retrieves the same conversation.

The mobile app now uses authenticated `/api/v1/triage/chats` session, history, detail, summary and SSE message endpoints. The older `/api/ai/chat` route remains a compatibility prototype and is not used for persisted patient consultations.

### P3. Appointment booking and management

- [ ] P-FR10: Select clinic, doctor, date and available slot; persist booking.
- [ ] P-FR11: Reschedule to an available slot atomically.
- [ ] P-FR12: Filter recommendations using triage/medical needs; scope requires a top-five matching list.
- [ ] P-FR13: Cancel an upcoming appointment and release its capacity.
- [ ] P-FR14: Display a unique persisted booking confirmation.
- [ ] P-FR15: Display updated estimated wait time using queue/check-in and triage data.
- [ ] P-FR16: Respect online versus walk-in capacity configuration shared with clinic scheduling.
- [ ] Integration acceptance: simultaneous attempts cannot double-book; rescheduling failure preserves the original booking.

### P4. Notification and reminder

- [ ] P-FR17: Generate and deliver appointment reminders at the configured interval.
- [ ] P-FR18: Generate and deliver medication reminders from active prescription schedules.
- [ ] Supporting persistence: device registration, schedule/delivery state and cancellation/update behavior when appointments or prescriptions change.
- [ ] Agree supporting UI scope: permissions/settings and optional notification inbox; these screens are implementation proposals, not separately numbered report requirements.

### P5. Payment

- [ ] P-FR19: Pay outstanding invoices using the selected sandbox gateway.
- [ ] P-FR20: View chronological completed transaction history and details.
- [ ] P-FR21: View invoice line items and consistent totals.
- [ ] P-FR22: Reflect verified successful payment in invoice status.
- [ ] P-SCOPE02: Request/download insurance claims and medical reports only after verified payment (section 1.4.2).
- [ ] Integration acceptance: backend calculates authoritative amounts and handles duplicate callbacks without duplicate payment effects; client cannot mark an invoice paid.

## Clinic requirements

All implementation statuses below are unverified until the partner repository is available.

### C1. Clinic registration and authentication

- [ ] C-FR01: Register clinic name, operating hours, specialization, address and contacts.
- [ ] C-FR02: Submit regulatory credentials/identifiers and required documents.
- [ ] C-FR03: Verified clinic users can log in.
- [ ] C-FR04: Authenticate before dashboard access; enforce appropriate user roles.
- [ ] C-FR05: Read/update clinic profile and storefront information.
- [ ] C-FR06: Administrator reviews submissions and approves/rejects them.
- [ ] C-FR07: Approved clinics receive a verified badge and appear in patient discovery as specified in scope.

Suggested UI inventory: registration/documents, login, pending/rejected status, profile editor, administrator review list/detail. Clinic users must not approve themselves.

### C2. Clinic analytics and reporting

- [ ] C-FR08: Read operational data from check-ins, transactions and bookings.
- [ ] C-FR09: Calculate patient volume, revenue and agreed KPIs from real records.
- [ ] C-FR10: Display charts/graphs and indicators.
- [ ] C-FR11: Restrict operational reports to authorized clinic staff.
- [ ] C-FR12: Export reports as PDF and CSV.

Analytics mainly reads/aggregates source records; it does not require arbitrary CRUD on revenue totals.

### C3. Slot management and appointment

- [ ] C-FR13: Create appointment slots.
- [ ] C-FR14: Edit slots with validation and safe handling of existing bookings.
- [ ] C-FR15: Delete only slots that are not booked.
- [ ] C-FR16: Expose real-time available slots to patients.
- [ ] C-FR17: Update availability immediately after changes.
- [ ] C-FR18: Notify clinic staff when appointments are booked/cancelled.
- [ ] C-FR19: Disable online booking for designated walk-in-only periods.

### C4. Treatment

- [ ] C-FR20: Scan and validate patient appointment QR codes.
- [ ] C-FR21: Mark valid check-in as Present without duplicate attendance records.
- [ ] C-FR22: Retrieve the authorized patient's profile and consultation information.
- [ ] C-FR23: Prescribe medication/dosage using a predefined medication list.
- [ ] C-FR24: Generate billing from prescriptions and clinic consultation fees.
- [ ] C-FR25: Save consultation records in patient history.
- [ ] C-SCOPE01: Capture diagnosis/consultation notes and applicable treatment charges (section 1.4.2 and proposed solution).
- [ ] Supporting data: agree who maintains medication catalog and clinic prices; define draft editing versus finalized record amendment.

### C5. OCR medical record tracking and comparison

- [ ] C-FR26: Accept patient medical report image uploads, shared with P-FR04.
- [ ] C-FR27: Extract medical information through the chosen OCR/extraction implementation.
- [ ] C-FR28: Clean and persist extracted information chronologically.
- [ ] C-FR29: Authorized patient/doctor can read historical reports.
- [ ] C-FR30: Select two reports and compare corresponding indicators side by side.
- [ ] C-FR31: Display differences and trends with consistent units and dates.
- [ ] Integration acceptance: private original files, extraction failure states and human review of extracted values before treating them as confirmed data.

## Incremental implementation order

1. Shared identity foundation: agree authentication authority and roles; patient registration/login/profile plus clinic onboarding/login/profile/admin verification.
2. Scheduling: clinic/doctor discovery, clinic slot CRUD and patient booking/read/reschedule/cancel.
3. Check-in and treatment: secure QR, queue, consultation records, prescriptions and generated invoices.
4. Medical records: private upload/history/management and comparison UI, followed by validated extraction integration.
5. Chat sessions: persisted chat/history/result UI, then full triage and recommendation integration.
6. Reminders: prescription/appointment-driven schedules and supporting UI, then actual delivery.
7. Payments/documents: invoice/history/document UI, then verified sandbox payment and access gating.
8. Analytics: calculate/export from the integrated operational data.

All ten modules remain in scope. The order separates UI/persistence from advanced integration; it does not remove any report requirement.

## First increment acceptance checklist

- [ ] Choose one identity authority and align the API contract; do not independently implement competing patient and clinic authentication schemes.
- [ ] Agree identity IDs, patient profile fields, clinic fields, staff membership, roles and approval states.
- [ ] Review first schema migration and access rules together.
- [ ] Patient registration persists; duplicate/invalid registrations fail clearly.
- [ ] Real login returns the correct profile; profile updates survive logout/login.
- [ ] Clinic registration persists with pending status; admin approval/rejection is enforced on the server.
- [ ] Verified clinic staff can read/edit only their clinic's allowed fields.
- [ ] Cross-patient and cross-clinic access tests fail safely.
- [ ] Record UI screenshots plus API/persistence test evidence before marking this increment done.

The remaining P1 record/QR features are tracked in increments 3-4; finishing this foundation does not mean the whole P1 module is complete.

## Decisions and report inconsistencies to resolve

- Partner report still references Firebase (for example PDF page 55), while current local architecture selects Supabase PostgreSQL/Storage. Agree and update documentation before implementation.
- Patient report describes KNN/Decision Tree classification; current backend is a Gemini reply prototype. Keep this requirement visible and agree the assessed algorithm approach rather than silently substituting it.
- Patient section 3.4.1 labels its first table "Clinic Registration" although its FR01-FR05 describe patients. This checklist maps by requirement content.
- Identity QR in the patient scope and appointment-specific QR in P-FR05 need one agreed contract; use the active-appointment requirement when designing check-in.
- Existing API contract is a draft and does not cover every report requirement, including all profile, rescheduling, reminder, history and clinic administration operations.
- Obtain the partner web repository/path before assigning completion statuses to clinic modules.

## Code evidence

- `app/lib/features/auth/data/auth_service.dart`: hardcoded credentials and mock token.
- `app/lib/features/auth/presentation/register_screen.dart`: account button only navigates back.
- `app/lib/features/auth/presentation/login_screen.dart`: login UI includes basic validation/loading/error handling.
- `app/lib/core/routing/router.dart`: six routes; no authentication redirect implemented here.
- `app/lib/features/booking/presentation/booking_screen.dart`: static doctor card, empty booking action.
- `app/lib/features/payments/presentation/payment_screen.dart`: static invoice and empty payment/document actions.
- `app/lib/features/chatbot/data/chatbot_service.dart`: HTTP call to prototype AI endpoint.
- `backend/backend/src/main/java/com/careLink/backend/ai/AiController.java`: reply endpoint, no session/history CRUD.
- `backend/backend/src/main/java/com/careLink/backend/config/PrototypeSecurityConfig.java`: prototype AI endpoint is permitted without authentication.
