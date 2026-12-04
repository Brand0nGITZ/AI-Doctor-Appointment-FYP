# CareLink — AI-Driven Clinic Management and Patient Consultation Ecosystem

CareLink connects patients and clinics in one workflow. Patients check their symptoms with an AI assistant (paired with a deterministic rule-based urgency tree), find top-matching doctors, book or reschedule appointments, check in with a signed QR code, view live wait estimates, pay bills via Stripe sandbox, keep OCR-extracted medical reports, and receive appointment and medication push reminders. Clinics manage verification, doctors, slots, the live patient queue, treatments, billing, analytics and medical reports.

## Project structure

| Folder | What it is |
| --- | --- |
| `app` | Flutter patient app (Android) |
| `clinic-web` | React + TypeScript web portal for clinic staff, doctors and the CareLink admin |
| `backend/backend` | Spring Boot 4 (Java 21) REST/SSE API shared by the app and website |
| `ocr-service` | Local FastAPI + PaddleOCR service (CPU or optional NVIDIA GPU) for uploaded medical reports |
| `supabase` | SQL migrations and RPC setup for Supabase PostgreSQL |
| `scripts` | Windows launcher script (`start-carelink.ps1`) |
| `docs` | API contract, setup guides, architecture notes and diagrams |

Firebase Authentication handles sign-in across all roles. Supabase provides PostgreSQL and private file storage accessed only by the backend. Gemini (symptom assessment), PaddleOCR (medical report extraction), Firebase Cloud Messaging (reminders), and Stripe (card test mode + verified webhook) are all called from the backend.

## Prerequisites

- **Java 21**, **Node.js 24 LTS**, **Flutter (stable)**, and **Android Studio** with a **Pixel 7** Android Virtual Device (AVD).
- **Python 3.11** for the CPU OCR service, or **Python 3.12 + an up-to-date NVIDIA driver** for optional GPU-accelerated OCR (no separate CUDA toolkit install needed).
- **Firebase project** (`ai-doctor-appointment-fyp`) with Email/Password sign-in enabled, plus a Firebase Admin service-account JSON stored **outside** this folder.
- **Supabase project** with PostgreSQL and two private storage buckets: `clinic-credentials` and `medical-reports`.
- **Google Gemini API key** for the symptom triage chatbot.
- **Optional — Stripe CLI** (`winget install Stripe.StripeCli`) to forward test-mode payment webhooks to the local backend.
- **Optional — Cloudflare Tunnel** (`winget install Cloudflare.cloudflared`) so check-in QR links can be opened by a phone on any network during demos.

## First-time installation

Run all commands from the CareLink project root folder.

### 1. Set up the local OCR service

**CPU (default):**

```powershell
Set-Location .\ocr-service
py -3.11 -m venv .venv
.\.venv\Scripts\python.exe -m pip install --upgrade pip
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

**Optional NVIDIA GPU (about 3–5× faster):**

```powershell
Set-Location .\ocr-service
py -3.12 -m venv .venv-gpu
.\.venv-gpu\Scripts\python.exe -m pip install -r requirements-gpu.txt
```

When `.venv-gpu` exists, both `Start CareLink.cmd` and the OCR service pick the GPU automatically (set `OCR_DEVICE=cpu` to force CPU). See [ocr-service/README.md](ocr-service/README.md) for details.

### 2. Configure backend environment variables

Create `backend/backend/.env` (or `.env.local`) from [backend/backend/.env.example](backend/backend/.env.example) and fill in:

- Supabase database credentials (`SUPABASE_DB_URL`, `SUPABASE_DB_USERNAME`, `SUPABASE_DB_PASSWORD`) and storage credentials (`SUPABASE_PROJECT_URL`, `SUPABASE_SERVICE_ROLE_KEY`).
- `FIREBASE_SERVICE_ACCOUNT_PATH` pointing to your Firebase Admin JSON file outside this repository.
- `GOOGLE_API_KEY` (models default to `gemini-3.5-flash-lite` with automatic fallback to `gemini-3.5-flash`).
- `ATTENDANCE_QR_SECRET` and `TEMP_PASSWORD_ENCRYPTION_KEY`.
- Optional: `STRIPE_SECRET_KEY` and `STRIPE_WEBHOOK_SECRET` for test-mode card payments, and `MAIL_*` for clinic registration emails.

The backend loads `.env` and `.env.local` automatically at startup and applies Flyway database migrations (`backend/backend/src/main/resources/db/migration`).

### 3. Install and configure the clinic web portal

Create `clinic-web/.env.local` from [clinic-web/.env.example](clinic-web/.env.example) and set `VITE_FIREBASE_API_KEY`, then install dependencies:

```powershell
Set-Location .\clinic-web
npm ci
```

### 4. Fetch Flutter patient app packages

```powershell
Set-Location .\app
flutter pub get
```

Never commit `.env` files, service-account JSONs, or real API keys, and never place server secrets in `VITE_` variables.

## One-click start (Windows)

Double-click `Start CareLink.cmd` in the project root. It runs `scripts/start-carelink.ps1` to start any component not already running:

1. Local PaddleOCR service on `http://127.0.0.1:8001` (uses `.venv-gpu` automatically if present)
2. Optional `cloudflared` tunnel for public check-in QR links
3. Spring Boot backend on `http://127.0.0.1:8080`
4. Optional Stripe CLI webhook forwarding to `/api/v1/payments/stripe/webhook`
5. Clinic/admin web portal on `http://localhost:5173`
6. Android Pixel 7 emulator (`emulator-5554`) and Flutter patient app

Process logs are written to `.carelink-logs`.

## Running and testing each component manually

**OCR service** (health check at `http://127.0.0.1:8001/health`):

```powershell
Set-Location .\ocr-service
.\.venv\Scripts\python.exe -m uvicorn app:app --host 127.0.0.1 --port 8001
```

*(Swap `.venv` for `.venv-gpu` if using an NVIDIA GPU.)*

**Backend** (`http://localhost:8080`):

```powershell
Set-Location .\backend\backend
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run
```

**Stripe webhook forwarding** (optional, required for online sandbox payment confirmation):

```powershell
stripe listen --events checkout.session.completed,checkout.session.async_payment_succeeded --forward-to localhost:8080/api/v1/payments/stripe/webhook
```

**Clinic web portal** (`http://localhost:5173`):

```powershell
Set-Location .\clinic-web
npm run test
npm run dev
```

- Clinic login: `http://localhost:5173/clinic/login`
- New clinic registration: `http://localhost:5173/clinic/register`
- Admin login: `http://localhost:5173/admin/login`

**Patient mobile app** (connects to the local backend via `http://10.0.2.2:8080` on Android emulator):

```powershell
Set-Location .\app
flutter analyze
flutter test
flutter run -d emulator-5554
```

See [app/README.md](app/README.md) for the medical-report OCR walkthrough.

## Documentation

- [docs/api_contract.md](docs/api_contract.md): backend REST and SSE endpoints.
- [docs/identity_setup.md](docs/identity_setup.md): Firebase Authentication and Supabase RPC setup.
- [docs/admin_setup.md](docs/admin_setup.md): creating the CareLink platform administrator account.
- [docs/poc_medical_document_validation.md](docs/poc_medical_document_validation.md): proof-of-concept OCR medical report validation rules.

Use only synthetic/made-up patient and clinic data during development and demonstrations.
