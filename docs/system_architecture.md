# System Architecture & Technical Specifications

> Identity increment (2026-09-05): **Firebase Authentication is the canonical identity provider**. Flutter sends Firebase ID tokens to Spring Boot, which verifies them with Firebase Admin SDK and performs server-owned PostgreSQL operations through restricted Supabase RPCs. See [identity_setup.md](identity_setup.md).

This document describes the recommended architecture for the **AI-Driven Clinic Management and Patient Consultation Ecosystem**. The design favours services that are practical for a two-person Final Year Project while preserving a clear path to a production-style deployment.

> [!IMPORTANT]
> Google AI Studio is used to create and test prompts and to obtain credentials. At runtime, the Spring Boot backend calls the **Gemini Developer API**. The Gemini API key must remain a server-side environment secret and must never be embedded in Flutter or React.

---

## 1. Recommended Architecture

The system has three main tiers: **Client Tier** (Flutter and React), **Application Tier** (Spring Boot and the Gemini Developer API), and **Managed Data Tier** (Supabase PostgreSQL and Supabase Storage).

```mermaid
graph TB
    subgraph clients["Client Tier"]
        flutter["Flutter Mobile App<br>(Patient Client)"]
        react["React Web Dashboard<br>(Clinic Client)"]
    end

    subgraph application["Application Tier"]
        springboot["Spring Boot Server<br>(REST, WebSocket, validation and orchestration)"]
        gemini["Gemini Developer API<br>(prompts configured in Google AI Studio)"]
    end

    subgraph data["Supabase Managed Data Tier"]
        postgres[("Supabase PostgreSQL<br>(relational application data)")]
        storage["Supabase Private Storage<br>(medical PDFs, images and reports)"]
    end

    subgraph external["External Services"]
        auth["Firebase Authentication"]
        payment["Stripe / PayPal Sandbox"]
        fcm["Firebase Cloud Messaging"]
    end

    flutter -->|HTTPS REST + access token| springboot
    flutter -->|Email/password authentication| auth
    springboot -->|Verify Firebase ID token| auth
    react -->|HTTPS REST + access token| springboot
    react -->|WebSocket live events| springboot
    flutter -->|FCM listener| fcm

    springboot -->|HTTPS + server-side API key| gemini
    springboot -->|JDBC / JPA / Hibernate| postgres
    springboot -->|Storage API: signed URLs and object access| storage
    springboot -->|Payment SDK + verified webhook| payment
    springboot -->|Firebase Admin SDK| fcm

    flutter -.->|Direct upload using a short-lived signed URL| storage
```

### Why this version is simpler

* **No Vertex AI setup:** prompts are developed in Google AI Studio and the backend calls the Gemini Developer API directly.
* **No Google Cloud Storage bucket:** Supabase Storage holds private PDFs and images alongside the project database.
* **No separate Document AI service for the FYP:** the backend can send a small PDF/image to Gemini for structured field extraction. Keep human review because AI-extracted medical values can be wrong.
* **Managed PostgreSQL:** Supabase supplies the PostgreSQL instance, browser dashboard, Storage and optional Auth/Realtime features.
* **One trusted backend:** Spring Boot owns authorization, booking rules, payments, AI safety checks and audit logging.

---

## 2. Component Breakdown

### A. Mobile Application (Flutter)

* **Role:** Patient-facing client.
* **Primary features:** registration, patient profile, medical-record upload, symptom-assessment chat, clinic discovery, booking, QR display, payment and push notifications.
* **Security:** Firebase SDK persists the user session and supplies short-lived ID tokens sent as Bearer tokens. The app never contains a Gemini API key, database password, Firebase service account or Supabase service-role key.

### B. Web Dashboard (React)

* **Role:** Clinic-facing client for nurses, doctors and administrators.
* **Primary features:** clinic registration, appointment and slot management, QR check-in, treatment records and analytics.
* **Real-time updates:** uses a WebSocket connection to Spring Boot for new-booking and check-in events.

### C. Application Backend (Spring Boot)

* **Role:** Trusted API, business-logic and integration layer.
* **Primary features:** access-token validation, authorization, CRUD operations, transactional slot booking, AI request orchestration, output validation, payment-webhook verification and notification scheduling.
* **Suggested libraries:** Spring Security, Spring Web, Spring WebSocket, Spring Data JPA/PostgreSQL driver, an HTTP client for the Gemini and Supabase Storage APIs, Stripe SDK and Firebase Admin SDK.
* **Secret management:** load `GEMINI_API_KEY`, database credentials, Supabase server credentials and payment secrets from environment variables or a secret manager.

### D. Supabase PostgreSQL Database

PostgreSQL remains the recommended database engine; **Supabase is the easier managed way to use it**. The project has strongly related data and needs constraints and transactions, especially to prevent two patients from booking the same slot.

Suggested schema modules:

* `users`, `patients`, `clinic_staff`, `doctors`, `clinics`
* `appointment_slots`, `appointments`, `check_ins`
* `triage_sessions`, `triage_messages`, `triage_results`
* `medical_records`, `extracted_metrics`
* `treatments`, `prescriptions`, `invoices`, `transactions`

Use foreign keys, a unique constraint on the booked slot, and database transactions for booking and payment-status changes. If the clients access Supabase directly for any feature, enable Row Level Security (RLS); otherwise keep the database reachable only by Spring Boot.

### E. Supabase Storage

Storage holds binary files while PostgreSQL stores only their metadata and object paths. Use a **private bucket**, per-patient object paths, file-size/content-type restrictions, and short-lived signed URLs. Do not save permanent public URLs for medical files.

Example object path:

```text
patients/{patientId}/medical-records/{recordId}/{sanitizedFileName}
```

---

## 3. AI and Document Processing Flows

### Flow A: Medical Record Upload and Structured Extraction

```mermaid
sequenceDiagram
    autonumber
    participant App as Patient App
    participant API as Spring Boot
    participant Store as Supabase Storage
    participant AI as Gemini Developer API
    participant DB as Supabase PostgreSQL

    App->>API: Request upload intent (name, type and size)
    API->>API: Authorize user and validate metadata
    API-->>App: Return short-lived signed upload URL and object path
    App->>Store: Upload PDF/image directly
    App->>API: Notify upload complete using object path
    API->>Store: Download private object on server
    API->>AI: Send document with a strict structured-output schema
    AI-->>API: Return extracted candidate metrics
    API->>API: Validate types, units and allowed fields
    API->>DB: Save object path, status and extracted metrics
    API-->>App: Return extraction result marked for review
```

For an FYP, use small test documents and send them inline to Gemini. The Gemini Files API can be introduced later for larger or repeatedly referenced documents. AI output must be treated as a draft: the doctor or patient should confirm extracted values before they become part of the displayed health history.

### Flow B: Symptom Assessment with Google AI Studio / Gemini

1. Develop and test the system prompt and JSON response schema in Google AI Studio.
2. Store only the selected prompt version/configuration in source control; keep the API key outside source control.
3. Flutter posts each message to `/api/v1/triage/chats/{sessionId}/messages`.
4. Spring Boot adds the approved system instruction and minimal conversation context, then calls the Gemini Developer API.
5. Spring Boot validates the structured response, applies deterministic red-flag rules, logs the session, and returns a safe response to Flutter.

The model should produce an urgency suggestion and next-step guidance, not a diagnosis. Emergency red flags should also be checked in normal backend code so safety does not depend entirely on an LLM response.

---

## 4. Database and Storage Decision

| Option | Ease for this FYP | Fit for appointments and billing | Recommendation |
| :--- | :--- | :--- | :--- |
| **Supabase PostgreSQL + Storage** | Easy managed setup and one dashboard | Excellent: SQL joins, constraints and transactions | **Recommended** |
| Plain/self-hosted PostgreSQL + GCS | More configuration and two platforms | Excellent | Good, but unnecessarily complex for the FYP |
| Firebase Firestore + Firebase Storage | Very quick Flutter setup | Possible, but relational queries, reporting and consistency rules require more design | Choose only if the team strongly prefers NoSQL |
| SQLite | Easiest for a single-device demo | Poor for shared mobile/web users and concurrent bookings | Prototype only; not the system database |
| MongoDB | Easy document storage | Weaker natural fit for the relational core and reporting | No clear advantage here |

**Decision:** use **Supabase-managed PostgreSQL** as the system of record and **Supabase Storage** for uploaded files. This is easier than replacing relational data with a NoSQL model, and it keeps a conventional database design that is straightforward to justify in an FYP report.

---

## 5. Safety, Privacy and FYP Scope

* Treat the feature as **symptom assessment/triage support**, not medical diagnosis or clinical advice.
* Use synthetic or explicitly consented, de-identified test data during development and evaluation.
* Do not submit personal medical information through unpaid Gemini API/AI Studio services.
* Keep medical buckets private and return short-lived signed URLs only after authorization.
* Record prompt version, model identifier, timestamp and validation outcome for reproducible FYP testing; do not log raw API keys or unnecessary personal data.
* Display an emergency notice and direct users to local emergency services when red-flag symptoms are detected.

---

## 6. Notifications and Alerts

1. **Web dashboard:** Spring Boot broadcasts booking and check-in messages to a clinic-specific WebSocket destination such as `/topic/clinic/{clinicId}/live`.
2. **Mobile push:** Spring Boot uses Firebase Admin SDK and a scheduler to send appointment and medication reminders through FCM.

For a later simplification, Supabase Auth can replace custom password/JWT implementation and Supabase Realtime can replace some WebSocket code. They are optional; avoid changing both during the first architecture migration.
