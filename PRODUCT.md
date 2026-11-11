# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

General Malaysian patients of any age, including older and less tech-savvy people. They open the app when they feel unwell or need to see a doctor: they describe symptoms, are steered to suitable care, then book, pay for and manage a clinic appointment. Clarity and confidence matter more than information density.

Clinic staff (receptionists, doctors and the CareLink admin) use a separate React product, `clinic-web`, on desktop browsers. It shares CareLink's visual language (the appointment-card world in DESIGN.md) so a clinic recognises the same appointment a patient holds, but it is an Operate surface: dense tables, queues and forms for a working day, not patient flows.

## Product Purpose

CareLink is a patient app that covers a whole clinic visit in one place: AI symptom triage, appointment booking and rescheduling, payment, insurance claims, medical records and medication reminders. It is a final-year project (FYP) prototype backed by a Spring Boot API, Supabase PostgreSQL and Firebase Auth.

Success means a patient goes from "I don't feel well" to a confirmed, paid appointment with the right doctor without confusion, and can find their records, receipts and reminders afterwards.

## Positioning

The whole visit lives in one place, and AI triage starts it. The symptom chatbot assesses what the patient describes and points them to the right care before they book, so booking follows from triage instead of starting from a blank doctor list. A generic clinic-booking app offers the list; CareLink offers the path.

## Operating Context

- Patients use the app on Android phones, often while unwell, anxious or in a hurry.
- Flow: triage chat → triage result → choose a clinic or doctor and a slot → pay (Stripe Checkout) → appointment management (reschedule, cancel, check-in by QR or manual code, online appointments with no-show handling) → records and receipts.
- Medical reports (PDF, JPEG or PNG, max 10 MB) are uploaded privately and their text is extracted by a local PaddleOCR service.
- Push notifications (Firebase Messaging) carry reminders.
- Location is used to find nearby clinics.

## Capabilities and Constraints

- Flutter app (`app/`) using Material, `go_router` and `provider`, with Atkinson Hyperlegible and Overpass Mono bundled as assets; the theme lives in `app/lib/core/theme/theme.dart`.
- Clinic web (`clinic-web/`): React + Vite, styled from one stylesheet, `clinic-web/src/styles.css`.
- Feature modules: auth/profile, chatbot (triage, history), booking, payments (checkout, history, insurance claims), records (OCR), medication reminders, home.
- Identity: Malaysian IC numbers in the format `YYMMDD-SS-NNNN`.
- Currency: Malaysian ringgit (RM).
- Rescheduling (P-FR11) must really work; it is not a mockup.
- Only Android is in scope. The Windows and web folders are Flutter scaffolding, not targets.
- Undecided: localisation beyond English, a formal accessibility standard, and the wording and placement of the AI-triage medical disclaimer.

## Brand Commitments

- Name: CareLink.
- Logo: `app/assets/branding/carelink_logo.png`.

## Evidence on Hand

- Logo asset (above).
- Symptom triage dataset: `docs/symptom_triage_dataset.csv` and `.jsonl`.
- Demo health report image: `carelink_demo_health_report_1.png`.
- FYP proposal and report PDFs in the repo root define the functional requirements (P-FR numbers).
- No real testimonials, clinic partners, usage numbers or pricing exist. Do not invent them.

## Product Principles

1. **Triage first, booking follows.** Each step should carry forward what the patient has already told the app.
2. **Calm under stress.** Users may be unwell or worried; every screen has one obvious next step and plain language.
3. **Usable by any age.** Generous targets, readable text and familiar Android patterns beat novelty.
4. **Trust through honesty.** Show real states (pending payment, unverified clinic, failed upload) plainly; never imply a diagnosis or a confirmation that has not happened.
