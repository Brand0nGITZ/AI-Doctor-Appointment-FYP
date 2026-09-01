# Architecture & Flowchart Roadmap
## AI-Driven Clinic Management and Patient Consultation Ecosystem

This document provides a comprehensive technical overview of the system architecture, the end-to-end functional flows, the developer module ownership split, and the project development roadmap for this Final Year Project (FYP).

---

## 1. Developer Module Ownership Matrix

The project is split between **Developer A (Patient / Mobile Side)** and **Developer B (Clinic / Web Side)**. The table below highlights the ownership and system integration touchpoints:

| Module ID | Module Name | Primary Developer | Core Technologies | Integration Touchpoint |
| :--- | :--- | :--- | :--- | :--- |
| **MOD-01** | Patient Registration & Authentication | **Developer A (Patient)** | Flutter, Spring Security, JWT | Issues JWT for patient identity; stored in secure storage. |
| **MOD-02** | Clinic Registration & Verification | **Developer B (Clinic)** | React, Spring Security, JWT | Verifies clinic credentials and adds a "Verified Badge" in search. |
| **MOD-03** | AI Triage & Urgency Classification | **Developer A (Patient)** | Flutter, Gemini Developer API, Google AI Studio, Spring Boot | Backend sends a safety-scoped prompt and validates Low/Med/High urgency output. |
| **MOD-04** | Medical Record Upload & AI Extraction | **Developer B (Clinic)** | React, Gemini Developer API, Supabase Storage, Spring Boot | Patient uploads to private Storage; backend sends the file to Gemini for structured extraction and human review. |
| **MOD-05** | Chronological Health Benchmarking | **Developer B (Clinic)** | React, Supabase PostgreSQL, Spring Boot | Aligns reviewed historical medical metrics side-by-side (e.g. 2025 vs 2026). |
| **MOD-06** | Recommendation Engine (Top 5 Clinics) | **Developer A (Patient)** | Flutter, Supabase PostgreSQL, Recommendation Algorithm | Matches doctor specializations with extracted triage urgency/symptoms. |
| **MOD-07** | Slot Management & Appointment Booking | **Both** | Flutter (Booking) / React (Slot Setup), WebSockets | Admin sets slots (Online vs Walk-in); Patient books; WebSocket pops up. |
| **MOD-08** | Automated Medication Reminders | **Developer A (Patient)** | Flutter, Firebase Cloud Messaging (FCM), Cron | Periodically triggers push notifications for active prescriptions. |
| **MOD-09** | QR-Based Check-in & Treatment | **Developer B (Clinic)** | React Dashboard (Scanner), Flutter (QR Code) | Instant zero-entry check-in; doctor treatment panel with dropdowns. |
| **MOD-10** | Integrated Payments & Claim Generation | **Developer A (Patient)** | Flutter, Stripe/PayPal Sandbox, Spring Boot | Payment unlocks PDF/CSV claims, medical certificates, and reports. |
| **MOD-11** | Clinic Analytics & Reporting Dashboard | **Developer B (Clinic)** | React, Supabase PostgreSQL, Chart.js, Spring Boot | Calculates clinic KPIs, forecasts peak hours, and exports reports. |

---

## 2. Integrated System Architecture

The following diagram illustrates how both developers' components connect across the **Client Tier**, **Application Tier**, **Managed Data Tier**, and external integrations.

```mermaid
graph TB
    %% Client Tier
    subgraph clients["Client Tier (Frontend)"]
        flutter["Mobile Client (Flutter)<br>- Patient Registration<br>- Triage Chat UI<br>- QR Code Display<br>- Stripe Checkout<br>- Medication Reminders"]
        react["Web Dashboard (React)<br>- Clinic Onboarding<br>- Slot Management<br>- Live WebSocket Alerts<br>- Doctor Treatment Panel<br>- Analytics Charts"]
    end

    %% Application Tier
    subgraph application["Application Tier (Backend)"]
        springboot["Spring Boot REST & WS Server<br>- Auth (JWT Verification)<br>- Dynamic Slot Allocator<br>- Document & AI Orchestrator<br>- Billing Webhooks<br>- Scheduler (FCM alerts)"]
    end

    %% Data & AI Tier
    subgraph data["Supabase Data Tier"]
        postgres[("Supabase PostgreSQL<br>- Profiles & Clinics<br>- Appointment Slots<br>- Triage Logs<br>- Reviewed Health Metrics<br>- Billing Transactions")]
        storage["Supabase Private Storage<br>- Medical Records (PDFs/Images)<br>- Exported CSV/PDF Reports"]
    end

    subgraph ai["Google AI Tier"]
        gemini["Gemini Developer API<br>- Prompted/tested in Google AI Studio<br>- Urgency assessment<br>- Document field extraction"]
    end

    %% External Services
    subgraph external["External Sandboxes"]
        stripe["Stripe / PayPal Sandbox"]
        fcm["Firebase Cloud Messaging"]
    end

    %% Connections
    flutter -->|HTTPS: REST API & JWT| springboot
    flutter -->|FCM Push Listener| fcm
    react -->|HTTPS: REST API| springboot
    react -->|WebSocket: Live Notifications| springboot

    springboot -->|HTTPS: server-side API key + structured output| gemini
    springboot -->|Storage API: short-lived signed URLs| storage
    springboot -->|JDBC / JPA / Hibernate| postgres

    springboot -->|FCM Admin SDK| fcm
    springboot -->|Stripe API SDK| stripe

    flutter -.->|Direct Signed Upload| storage
```

---

## 3. End-to-End Functional Flowchart (The Patient Journey)

This flowchart represents the lifecycle of a patient interactively engaging with the ecosystem—from registration and symptom checking to QR check-in, treatment, checkout, and claiming.

```mermaid
flowchart TD
    start([Start: Patient App Opened]) --> register[Patient Registers & Logs In]
    register --> upload_intent{Upload Past Medical Record?}
    
    %% Record onboarding and AI-assisted extraction
    upload_intent -- Yes --> req_presigned[Request signed Supabase Storage URL]
    req_presigned --> upload_storage[Upload PDF/Image to private Storage]
    upload_storage --> notify_back[Notify Backend to Process Document]
    notify_back --> trigger_gemini[Gemini extracts candidate structured metrics]
    trigger_gemini --> human_review[Doctor or patient reviews extracted values]
    human_review --> save_metrics[Save approved metrics to Supabase PostgreSQL]
    save_metrics --> list_records[Display Chronological Benchmarking]
    list_records --> start_triage
    upload_intent -- No --> start_triage[Start Symptom Triage Chat]

    %% AI Triage & Booking
    start_triage --> chat_active[Interactive symptom assessment via Gemini Developer API]
    chat_active --> triage_complete{Triage Concluded?}
    triage_complete -- No --> chat_active
    triage_complete -- Yes --> classify_urgency[Classify Urgency: Low / Medium / High]
    classify_urgency --> rec_engine[Recommendation Engine matches Top 5 Clinics]
    rec_engine --> view_slots[View Clinic Slot Allocation]
    view_slots --> book_slot[Book Slot & Confirm Appt]
    book_slot --> ws_alert[Send Live WebSocket Event to Clinic Dashboard]

    %% QR Check-in & Consultation
    ws_alert --> patient_arrival[Patient arrives at Clinic & opens QR Code]
    patient_arrival --> clinic_scan[Clinic Dashboard scans QR Code]
    clinic_scan --> queue_checkin[Mark 'Present' & Update Live Queue]
    queue_checkin --> doctor_consult[Doctor Consultation Panel Open]
    doctor_consult --> view_history[Doctor views reviewed records side-by-side]
    doctor_consult --> diag_prescribe[Input Diagnosis & Select Prescriptions from Dropdown]
    diag_prescribe --> calc_billing[Calculate Treatment Billing Total]

    %% Checkout & Payments
    calc_billing --> checkout_intent[Create Checkout Intent on Mobile]
    checkout_intent --> stripe_pay[Stripe Checkout Web Interface]
    stripe_pay --> verify_webhook{Stripe Webhook Verified?}
    verify_webhook -- No --> pay_pending[Keep Documents Locked]
    verify_webhook -- Yes --> mark_paid[Mark Invoice as PAID]
    mark_paid --> unlock_docs[Unlock Digital MC, Prescriptions, & Claim Forms]
    unlock_docs --> push_reminder[Schedule Cron Medication Reminder notifications]
    push_reminder --> clinic_analytics[Update Clinic Dashboard Performance KPIs]
    clinic_analytics --> end_flow([End: Report Exported / Treatment Complete])
```

---

## 4. Specific Process Flows

### Flow A: Medical Record Upload and AI-Assisted Extraction
```mermaid
sequenceDiagram
    autonumber
    participant App as Patient App (Flutter)
    participant API as Spring Boot
    participant Store as Supabase Storage
    participant AI as Gemini Developer API
    participant DB as Supabase PostgreSQL
    App->>API: Request Upload Metadata (File Type, Name)
    API-->>App: Generate signed Supabase Storage upload URL
    App->>Store: Direct PUT (private file upload)
    App->>API: Notify Upload Complete (Object Key)
    API->>Store: Download private object
    API->>AI: Send document with structured-output schema
    AI-->>API: Return candidate metrics (e.g. glucose, cholesterol)
    API->>DB: Save object path and candidate metrics
    API-->>App: Return parsed summary marked for review
```

### Flow B: Real-Time Appointment Booking & QR Check-In
```mermaid
sequenceDiagram
    autonumber
    participant App as Patient App (Flutter)
    participant API as Spring Boot
    participant DB as Supabase PostgreSQL
    participant Web as React Dashboard
    App->>API: POST /api/v1/appointments (Book Slot)
    API->>DB: Persist Appointment Details (Status: CONFIRMED)
    API-->>Web: WebSocket Event: APPOINTMENT_BOOKED (Live Pop-up)
    Note over App: Patient arrives at Clinic
    App->>API: GET /appointments/{id}/qr (Request secure QR payload)
    API-->>App: Return encrypted QR payload
    Web->>API: POST /appointments/check-in (Send scanned payload)
    API->>DB: Update Appointment Status to PRESENT
    API-->>Web: WebSocket Event: PATIENT_ARRIVED (Refresh Queue)
```

---

## 5. Development Roadmap & Milestones

The project runs using an **Agile Methodology** with short development sprints leading to supervisor evaluations. The timeline below maps out the milestones:

### Timeline Roadmap

```mermaid
gantt
    title FYP Development Timeline & Sprint Roadmap (2026)
    dateFormat  YYYY-MM-DD
    section Proposal & Planning
    Submit Project Proposal (Form 1, 2, 3)     :milestone, active, 2026-04-10, 1d
    Proposal Moderation & Approval             :active, 2026-04-11, 2026-06-12
    section Documentation & Design
    Submit Chapter 1: Introduction            :crit, 2026-06-13, 2026-06-26
    Submit Chapter 2: Research Background     :crit, 2026-06-27, 2026-07-10
    Submit Chapter 3: Methodology             :crit, 2026-07-11, 2026-07-24
    Submit Chapter 4: System Design           :crit, 2026-07-25, 2026-08-14
    Submit Project I Portfolio (Chapters 1-4)  :milestone, active, 2026-09-04, 1d
    section Iterative Development
    Sprint 1: Core Authentication & Database Setup :2026-08-15, 2026-09-03
    Initial System Preview with Supervisor    :milestone, active, 2026-09-11, 1d
    Sprint 2: AI Triage, Document Extraction & Slots :2026-09-12, 2026-10-15
    Sprint 3: Payments, Analytics & Notification :2026-10-16, 2026-11-12
    section Testing & Finalization
    Submit Test/Experiment Plan                :active, 2026-11-13, 1d
    User Acceptance Testing (UAT) with Supervisor:milestone, active, 2026-11-20, 1d
    Make Good UAT Corrections (if any)        :2026-11-21, 2026-11-27
    Submission of Draft FYP Report             :active, 2026-12-04, 1d
    Submission of Final FYP Report            :milestone, active, 2026-12-11, 1d
```

### Key Milestone Flowchart

```mermaid
flowchart LR
    A[Proposal Approval<br>12-Jun-2026] --> B[Chapters 1-4 Submission<br>04-Sep-2026]
    B --> C[Initial System Preview<br>11-Sep-2026]
    C --> D[UAT Testing<br>20-Nov-2026]
    D --> E[Draft FYP Report<br>04-Dec-2026]
    E --> F[Final FYP Submission<br>11-Dec-2026]
```
