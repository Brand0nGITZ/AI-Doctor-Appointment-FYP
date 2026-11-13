# Module completion checklist

Status as of 2026-11-11, taken from the code in this repository. A ticked box means the feature is built and has automated tests or was checked on the emulator or clinic web. It does not mean it has passed formal acceptance testing. The September 2026 baseline this file used to hold is in git history.

## Sources

- Patient: `Yap Jin Kai Project I Portfolio .docx.pdf`, sections 1.4.2 and 3.4.1.
- Clinic: Chan Yi Lynn's report (`fyp report template.docx.pdf`), sections 1.4.2 and 3.4.1.
- P-FR and C-FR prefix the original requirement numbers so the two reports don't clash.

## Summary

| Module | Owner | Status |
| --- | --- | --- |
| Patient registration and authentication | Yap Jin Kai | Built; profile has name and phone only |
| Symptom chatbot | Yap Jin Kai | Built |
| Appointment booking and management | Yap Jin Kai | Built; no separate walk-in-only periods |
| Notification and reminder | Yap Jin Kai | Built |
| Payment | Yap Jin Kai | Built (Stripe test mode, card only) |
| Clinic registration and authentication | Chan Yi Lynn | Built |
| Clinic analytics and reporting | Chan Yi Lynn | Built |
| Slot management and appointment | Chan Yi Lynn | Built; no separate walk-in-only periods |
| Treatment | Chan Yi Lynn | Built |
| OCR medical record tracking and comparison | Chan Yi Lynn | Built |

## Patient requirements

### P1. Registration and authentication

- [x] P-FR01: Registration creates a Firebase account and a linked patient profile.
- [x] P-FR02: Firebase email/password login; the session survives app restarts.
- [x] P-FR03: Name, phone and IC checks in the app and on the server; a repeated IC is refused.
- [x] P-FR04: Upload, list, view, edit and delete medical reports; files are private.
- [x] P-FR05: A signed QR for the active appointment; the clinic checks its time window, owner and one-time use.
- [ ] P-SCOPE01: Profile editing covers name and phone. Emergency contacts and allergies are only recorded by the clinic for walk-ins, not by the patient.

### P2. Symptom chatbot

- [x] P-FR06: Start and save a symptom check.
- [x] P-FR07: Gemini asks follow-up questions; a rule-based decision tree (`TriageDecisionTree`) sets the urgency, with emergency rules that always win.
- [x] P-FR08: Past symptom checks listed newest first, each one reopenable.
- [x] P-FR09: Next steps and a "book a doctor" button that matches the result.

### P3. Appointment booking and management

- [x] P-FR10: Choose a doctor and free slot; the booking is saved and confirmed straight away.
- [x] P-FR11: Reschedule to another free slot; a refused move keeps the original booking.
- [x] P-FR12: Up to five doctors who treat the suggested specialty are listed first, falling back to General Practice.
- [x] P-FR13: Cancel an upcoming appointment; the slot becomes free again.
- [x] P-FR14: A unique booking reference and confirmation page.
- [x] P-FR15: After check-in, the app shows patients ahead and an estimated wait, counting urgent patients first.
- [ ] P-FR16: Walk-ins use slots nobody booked online. There is no setting to keep a period for walk-ins only.

### P4. Notification and reminder

- [x] P-FR17: Push reminders one day and one hour before an appointment; the patient can turn them off.
- [x] P-FR18: Medicine reminders from the doctor's prescription, with "taken" and "snooze".

### P5. Payment

- [x] P-FR19: Pay an outstanding invoice by card through Stripe (test mode).
- [x] P-FR20: Payment history, newest first, with details.
- [x] P-FR21: Invoice line items and totals from the backend.
- [x] P-FR22: An invoice shows as paid only after Stripe confirms it through the signed webhook.
- [x] P-SCOPE02: Insurance claim PDF available only after payment.

## Clinic requirements

### C1. Clinic registration and authentication

- [x] C-FR01: Register clinic name, hours, specialties, address and contacts.
- [x] C-FR02: Upload the SSM certificate and practice licence; the SSM details are read automatically.
- [x] C-FR03: Verified clinic staff can log in.
- [x] C-FR04: Front desk, doctor and admin each see only their own pages; the backend checks the role.
- [x] C-FR05: Read and update the clinic profile.
- [x] C-FR06: The admin approves, rejects or asks for more documents; clean applications are approved automatically.
- [x] C-FR07: Only approved clinics appear to patients; doctors checked against the MMC register show a verified badge.

### C2. Clinic analytics and reporting

- [x] C-FR08 to C-FR11: Reports and charts built from real bookings, check-ins and payments, for that clinic's staff only.
- [x] C-FR12: Export reports as PDF and CSV.

### C3. Slot management and appointment

- [x] C-FR13 to C-FR15: Create, edit and delete slots; booked slots can't be deleted.
- [x] C-FR16 and C-FR17: Patients see free slots straight away.
- [x] C-FR18: Clinic staff get an alert when a patient books or cancels.
- [ ] C-FR19: No setting to turn off online booking for walk-in-only periods (same gap as P-FR16).

### C4. Treatment

- [x] C-FR20 and C-FR21: Scan or type the patient's QR code; a second check-in is refused.
- [x] C-FR22: The doctor sees the patient's visit reason, symptom check and shared reports.
- [x] C-FR23: Prescribe from a list of medicines with dosage.
- [x] C-FR24: The invoice is made from the prescription and consultation fee.
- [x] C-FR25 and C-SCOPE01: Diagnosis, notes and treatments are saved to the patient's history.

### C5. OCR medical record tracking and comparison

- [x] C-FR26 to C-FR28: Upload reports; the PaddleOCR service reads them and the values are saved by date.
- [x] C-FR29: The patient and their doctor can read past reports.
- [x] C-FR30 and C-FR31: Compare two reports side by side, with changes in values (patient app and doctor page).

## Open points

- The patient report describes KNN and a Decision Tree. The code uses Gemini for the conversation and a rule-based decision tree for the urgency; there is no KNN. The report or the code should be brought in line.
- Walk-in-only periods (P-FR16, C-FR19) are not built.
