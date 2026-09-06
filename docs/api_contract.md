# Shared API Contract Specification

> Implementation update (2026-09-05): Firebase Authentication owns registration, login and session refresh. Spring Boot verifies Firebase ID tokens and synchronizes application profiles to Supabase PostgreSQL. See [identity_setup.md](identity_setup.md); its identity contract supersedes the illustrative payloads below.

This document details the HTTP REST API endpoints, JSON request/response schemas, and real-time events for the integration between the **Flutter Mobile App**, **React Web Dashboard**, and the **Spring Boot Backend**.

> [!IMPORTANT]
> All Gemini calls are made by Spring Boot. Neither client receives the Gemini API key. The AI endpoints provide research/demo symptom assessment rather than diagnosis, and development must use synthetic or de-identified data.

---

## 1. Global Specifications

### Base URLs
*   **Local Development**: 
    *   REST API: `http://localhost:8080/api/v1`
    *   WebSocket Server: `ws://localhost:8080/ws`

### Common Request Headers
```http
Content-Type: application/json
Authorization: Bearer <JWT_TOKEN_HERE>
```

### Global Error Response Schema
For non-2xx HTTP status codes, the backend returns:
```json
{
  "timestamp": "2026-06-03T17:45:00.000Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Detailed error message explanation.",
  "path": "/api/v1/auth/login"
}
```

---

## 2. Authentication & Onboarding Endpoints

### POST `/api/clinic-registration` (Clinic Registration)

The clinic web client sends `multipart/form-data` to `/api/clinic-registration` with a JSON `data` part and a PDF/JPEG/PNG `credential` part (maximum 10 MB). A Firebase ID token is required. Spring Boot stores the private Supabase Storage object path and returns the clinic profile with `verificationStatus: "PENDING"`; it never returns a password, service credential, or public credential URL.

### Clinic access endpoints

- `GET /api/clinics/me` returns the authenticated clinic profile.
- `GET /api/clinics/application-status` returns `PENDING`, `VERIFIED`, or `REJECTED` and an optional rejection reason.
- `GET /api/clinic-dashboard/summary` returns `403` unless the clinic is active and `VERIFIED`.

### POST `/auth/register` (Patient Registration)
*   **Description**: Registers a new patient.
*   **Request Body**:
```json
{
  "email": "patient@example.com",
  "password": "SecurePassword123!",
  "fullName": "John Doe",
  "phone": "+60123456789",
  "icNumber": "990101-14-1234",
  "dateOfBirth": "1999-01-01",
  "gender": "MALE"
}
```
*   **Success Response (201 Created)**:
```json
{
  "id": "p-983274",
  "email": "patient@example.com",
  "fullName": "John Doe",
  "message": "Registration successful. Please log in."
}
```

### POST `/auth/login` (Authentication)
*   **Description**: Authenticates user and issues a JWT token.
*   **Request Body**:
```json
{
  "email": "patient@example.com",
  "password": "SecurePassword123!"
}
```
*   **Success Response (200 OK)**:
```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "tokenType": "Bearer",
  "userId": "p-983274",
  "role": "PATIENT",
  "expiresIn": 86400
}
```

---

## 3. Medical Records & AI Extraction Endpoints

### POST `/records/upload-intent` (Request Supabase Storage Upload Signature)
*   **Description**: Requests a short-lived signed URL for uploading a photo/PDF to the private `medical-records` Supabase Storage bucket.
*   **Request Headers**: JWT Authorization Required
*   **Request Body**:
```json
{
  "fileName": "blood_report_2026.pdf",
  "contentType": "application/pdf",
  "fileSizeBytes": 428125
}
```
*   **Success Response (200 OK)**:
```json
{
  "storageObjectPath": "patients/p-983274/medical-records/rec-55231/blood_report_2026.pdf",
  "uploadUrl": "https://project-ref.supabase.co/<opaque-signed-upload-url>",
  "expiryTime": "2026-06-03T19:45:00.000Z",
  "expiresInSeconds": 7200
}
```

### POST `/records/process` (Trigger AI Extraction)
*   **Description**: Tells the backend that the private Storage upload is complete. The backend downloads the object, sends it to the Gemini Developer API using a strict structured-output schema, validates the response, and saves candidate metrics for human review.
*   **Request Headers**: JWT Authorization Required
*   **Request Body**:
```json
{
  "storageObjectPath": "patients/p-983274/medical-records/rec-55231/blood_report_2026.pdf",
  "recordType": "BLOOD_TEST",
  "notes": "Annual health screening"
}
```
*   **Success Response (202 Accepted - Processing in Background)**:
```json
{
  "recordId": "rec-55231",
  "status": "PROCESSING",
  "message": "AI-assisted document extraction started."
}
```

### GET `/records` (Get Extracted Medical Records)
*   **Description**: Returns all digitized metrics for doctor/patient side-by-side comparison.
*   **Success Response (200 OK)**:
```json
[
  {
    "recordId": "rec-55231",
    "uploadDate": "2026-06-03",
    "recordType": "BLOOD_TEST",
    "storageObjectPath": "patients/p-983274/medical-records/rec-55231/blood_report_2026.pdf",
    "extractionStatus": "REVIEW_REQUIRED",
    "extractedMetrics": {
      "cholesterol": { "value": 5.2, "unit": "mmol/L", "status": "HIGH" },
      "bloodGlucose": { "value": 4.8, "unit": "mmol/L", "status": "NORMAL" },
      "systolicBP": { "value": 125, "unit": "mmHg", "status": "NORMAL" }
    }
  }
]
```

---

## 4. AI Symptom Assessment (Gemini Developer API) Endpoints

### POST `/api/ai/chat/stream` (Current Guided-Triage Prototype)
*   **Description**: Streams a short Gemini response through Spring Boot using Server-Sent Events. The client sends up to 20 previous turns so the assistant can collect symptoms one focused question at a time.
*   **Request Headers**: `Content-Type: application/json`, `Accept: text/event-stream`, Firebase `Authorization: Bearer <id-token>`
*   **Request Body**:
```json
{
  "message": "Since yesterday",
  "history": [
    {"role": "assistant", "text": "What is the main symptom bothering you today?"},
    {"role": "user", "text": "I have a headache"},
    {"role": "assistant", "text": "When did the headache start?"}
  ]
}
```
*   **Stream Events**:
```text
event: token
data: {"text":"How severe is "}

event: token
data: {"text":"the headache from 0 to 10?"}

event: done
data: {"text":""}
```
*   **Behavior**: Each incomplete interview response asks exactly one question. Immediate red flags stop the interview and produce emergency guidance. Final decision-tree classification and persistence will be added to the session endpoints below.

### POST `/triage/chats` (Initialize Triage Session)
*   **Description**: Starts a new triage session.
*   **Request Headers**: JWT Authorization Required
*   **Success Response (201 Created)**:
```json
{
  "sessionId": "session-4432",
  "status": "ACTIVE",
  "createdAt": "2026-06-03T17:45:00.000Z"
}
```

### POST `/triage/chats/{sessionId}/messages` (Send Message)
*   **Description**: Sends the patient's description to Spring Boot. The backend adds the approved prompt developed in Google AI Studio, calls the Gemini Developer API with a server-side key, validates the structured result, and applies deterministic red-flag rules.
*   **Request Headers**: JWT Authorization Required
*   **Request Body**:
```json
{
  "messageText": "I have been having a severe, throbbing headache on the right side of my head for 2 days, and I feel nauseous."
}
```
*   **Success Response (200 OK)**:
```json
{
  "replyText": "Thank you for describing that. Are you experiencing any sensitivity to light or sound, or changes in your vision?",
  "urgencyStatus": "PENDING",
  "summary": null,
  "safetyNotice": "This tool does not provide a medical diagnosis. Seek emergency care for severe or rapidly worsening symptoms."
}
```

### GET `/triage/chats/{sessionId}/summary` (Get Final Urgency Classification)
*   **Description**: Returns the validated urgency suggestion after the symptom-assessment flow is complete. It must not present a diagnosis.
*   **Success Response (200 OK)**:
```json
{
  "sessionId": "session-4432",
  "status": "COMPLETED",
  "urgency": "MEDIUM",
  "suggestedAction": "Book a General Practitioner appointment within 24 hours.",
  "symptomSummary": "Right-sided throbbing headache with nausea for 2 days and reported sensitivity to light.",
  "isDiagnosis": false,
  "promptVersion": "triage-v1.0",
  "safetyNotice": "This is an urgency suggestion, not a diagnosis. Seek emergency care if symptoms are severe or worsening."
}
```

---

## 5. Clinic Discovery & Appointment Booking Endpoints

### GET `/clinics` (Find Clinics with "Top 5 recommendations")
*   **Description**: Queries doctor directory. Uses recommendation algorithm to match qualifications to symptom summary.
*   **Parameters**:
    *   `symptomSessionId`: *session-4432* (to calculate the matching recomendation)
    *   `latitude`: *3.1390*
    *   `longitude`: *101.6869*
*   **Success Response (200 OK)**:
```json
[
  {
    "clinicId": "c-101",
    "name": "Kuala Lumpur Family Clinic",
    "distanceKm": 1.2,
    "matchingScore": 95,
    "specialities": ["General Medicine", "Pediatrics"],
    "doctorName": "Dr. Sarah Tan",
    "recommendationReason": "Dr. Sarah has 10+ years experience in acute headache diagnoses."
  }
]
```

### GET `/clinics/{clinicId}/slots` (Retrieve Available Slots)
*   **Description**: Fetches open booking slots.
*   **Success Response (200 OK)**:
```json
{
  "clinicId": "c-101",
  "availableDates": [
    {
      "date": "2026-06-04",
      "slots": [
        { "slotId": "slot-001", "time": "09:00", "type": "ONLINE_BOOKING" },
        { "slotId": "slot-002", "time": "09:30", "type": "ONLINE_BOOKING" }
      ]
    }
  ]
}
```

### POST `/appointments` (Book Appointment)
*   **Description**: Books a specific slot.
*   **Request Headers**: JWT Authorization Required
*   **Request Body**:
```json
{
  "clinicId": "c-101",
  "slotId": "slot-001",
  "date": "2026-06-04",
  "triageSessionId": "session-4432"
}
```
*   **Success Response (201 Created)**:
```json
{
  "appointmentId": "app-77312",
  "status": "CONFIRMED",
  "queueNumber": "A-04",
  "qrCodePayload": "app:app-77312:p-983274"
}
```

---

## 6. QR Check-In & Treatment Endpoints

### GET `/appointments/{appointmentId}/qr` (Check-in QR Code Generation)
*   **Description**: Generates the secure payload that the mobile app displays as a QR Code for scanning at the clinic.
*   **Success Response (200 OK)**:
```json
{
  "appointmentId": "app-77312",
  "qrPayload": "app:app-77312:p-983274:timestamp:1780490100"
}
```

### POST `/appointments/check-in` (Clinic Scan Webhook)
*   **Description**: Triggered by the clinic's React Dashboard scanner. Marks patient as arrived.
*   **Request Body**:
```json
{
  "qrPayload": "app:app-77312:p-983274:timestamp:1780490100"
}
```
*   **Success Response (200 OK)**:
```json
{
  "appointmentId": "app-77312",
  "status": "PRESENT",
  "checkInTime": "2026-06-04T09:02:12.000Z"
}
```

---

## 7. Payments & Billing Sandbox (Stripe / PayPal)

### POST `/billing/checkout` (Create Payment Intent)
*   **Description**: Initiates transaction for treatment fees (prescription, consultation).
*   **Request Headers**: JWT Authorization Required
*   **Request Body**:
```json
{
  "appointmentId": "app-77312",
  "amount": 85.50,
  "currency": "MYR"
}
```
*   **Success Response (200 OK)**:
```json
{
  "invoiceId": "inv-90021",
  "clientSecret": "pi_3MtwF2LkdIwX7ixg0u8Z3dF8_secret_lKjN...",
  "sandboxMode": true
}
```

### POST `/billing/webhook` (Payment Callback Validation)
*   **Description**: Receive confirmation of payment success, marking documents as unlocked.
*   **Success Response (200 OK)**:
```json
{
  "invoiceId": "inv-90021",
  "status": "PAID",
  "documentsUnlocked": ["MC-77312", "PRESCRIPTION-77312"]
}
```

---

## 8. WebSockets Events (Clinic Dashboard)

### Subscribe Destination: `/topic/clinic/{clinicId}/live`
The React front-end subscribes to this WebSocket topic to listen for live events.

#### Event 1: New Appointment Booked
```json
{
  "eventType": "APPOINTMENT_BOOKED",
  "timestamp": "2026-06-03T17:59:00.000Z",
  "payload": {
    "appointmentId": "app-77312",
    "patientName": "John Doe",
    "slotTime": "09:00",
    "urgency": "MEDIUM"
  }
}
```

#### Event 2: QR Check-In Completed
```json
{
  "eventType": "PATIENT_ARRIVED",
  "timestamp": "2026-06-04T09:02:15.000Z",
  "payload": {
    "appointmentId": "app-77312",
    "queueNumber": "A-04",
    "patientName": "John Doe"
  }
}
```
