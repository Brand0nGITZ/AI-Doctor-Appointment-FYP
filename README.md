# CareLink — AI-Driven Clinic Management and Patient Consultation Ecosystem

This repository contains three application areas:

- `clinic-web`: React + TypeScript clinic registration and authentication portal.
- `backend/backend`: Spring Boot REST API, Firebase token verification, Supabase PostgreSQL persistence, and private credential upload.
- `app`: existing Flutter patient prototype.

## One-click startup (Windows)

Double-click `Start CareLink.cmd` in the repository root. The launcher starts only services that are not already running, launches the Pixel 7 emulator when necessary, and stores service output in `.carelink-logs`.

OCR dependencies must be installed once in `ocr-service/.venv`, and the backend environment file must contain valid Supabase and Firebase configuration.

## Clinic registration foundation

Clinic representatives create an email/password account with Firebase, then submit clinic details and a PDF/JPEG/PNG credential (maximum 10 MB) to Spring Boot. The backend verifies the Firebase ID token, uploads the file to the private Supabase `clinic-credentials` bucket, and transactionally creates `app_users`, `clinics`, and `clinic_staff` records. Only the private object path is stored.

`PENDING` and `REJECTED` clinics are restricted to the application-status page. Only `VERIFIED` clinics can call the dashboard endpoint. Disabled users are rejected by the backend. These rules are also reflected in React route guards.

If Firebase account creation succeeds but backend registration fails, the account remains signed in and the same registration form can be submitted again. The UI does not create another Firebase account. This avoids unsafe automated account deletion and makes storage/database outages recoverable.

## Prerequisites (Windows)

1. Install Java 21 and Node.js 24 LTS (or a currently supported Node.js LTS).
2. In Firebase Console for project `ai-doctor-appointment-fyp`, enable **Authentication → Sign-in method → Email/Password**.
3. Configure a Firebase password policy requiring at least 8 characters, uppercase, lowercase, and a number. The web client applies the same rule without sending passwords to Spring Boot.
4. Create/download a Firebase Admin service-account JSON and keep it outside this repository.
5. In Supabase, create a **private** Storage bucket named `clinic-credentials`. Do not add public read policies.
6. Obtain the Supabase PostgreSQL JDBC connection details and service-role key. The service-role key is backend-only.

## Environment setup (PowerShell)

Copy the templates:

```powershell
Copy-Item .\clinic-web\.env.example .\clinic-web\.env.local
Copy-Item .\backend\backend\.env.example .\backend\backend\.env.local
```

Edit `clinic-web\.env.local` and set the Firebase Web API key. Firebase web configuration is intentionally client-visible.

Spring Boot reads operating-system environment variables rather than `.env.local` automatically. Set them for the current PowerShell session (replace every placeholder):

```powershell
$env:SUPABASE_DB_URL = 'jdbc:postgresql://YOUR_HOST:5432/postgres?sslmode=require'
$env:SUPABASE_DB_USERNAME = 'postgres.YOUR_PROJECT_REF'
$env:SUPABASE_DB_PASSWORD = 'YOUR_DATABASE_PASSWORD'
$env:SUPABASE_PROJECT_URL = 'https://hhzcbveaixhhciydwqru.supabase.co'
$env:SUPABASE_SERVICE_ROLE_KEY = 'YOUR_SERVICE_ROLE_KEY'
$env:FIREBASE_SERVICE_ACCOUNT_PATH = 'C:\secure\firebase-service-account.json'
$env:CLINIC_WEB_ORIGIN = 'http://localhost:5173'
```

Never put real secrets in `.env.example`, commit them, or expose them through `VITE_` variables.

## Start the backend

Flyway applies `V1__clinic_registration_foundation.sql` at startup. It creates the three clinic tables when absent and adds the registration fields when the tables already exist.

```powershell
Set-Location .\backend\backend
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

The API starts at `http://localhost:8080`.

## Start the clinic web app

Open a second PowerShell window:

```powershell
Set-Location .\clinic-web
npm install
npm run test
npm run dev
```

Open `http://localhost:5173/clinic/register`.

For a production build:

```powershell
npm run build
```

## Manual access-state test

1. Register a unique Firebase email and clinic registration number. Confirm redirect to `/clinic/application-status` with `PENDING` status.
2. Locate the clinic row in Supabase Table Editor. For a verified test, set `verification_status` to `VERIFIED`, sign out/in, and confirm `/clinic/dashboard` opens.
3. Set `verification_status` to `REJECTED` and add a `rejection_reason`. Sign out/in and confirm the reason appears on the status page and the dashboard remains blocked.
4. Set the related `app_users.is_active` to `false`; protected backend requests must return `403`.
5. Test logout from the status page and dashboard. Direct protected-route navigation must return to login.
6. Test password mismatch, a `.txt` credential, and a file larger than 10 MB; each must be rejected before submission.

Use only synthetic clinic information and non-sensitive sample credentials during development.

## Clinic endpoints

- `POST /api/clinic-registration` — multipart parts `data` (JSON) and `credential` (file).
- `GET /api/clinics/me`
- `GET /api/clinics/application-status`
- `GET /api/clinic-dashboard/summary` — verified clinics only.

Every clinic endpoint requires `Authorization: Bearer <Firebase-ID-token>`.
