# CareLink — AI-Driven Clinic Management and Patient Consultation Ecosystem

CareLink connects patients and clinics. Patients check their symptoms with an AI assistant, book a doctor, check in with a QR code, see their wait time, pay their bill and keep their medical reports. Clinics manage doctors, slots, the patient queue, treatments, billing and reports.

## Parts of the project

| Folder | What it is |
| --- | --- |
| `app` | Flutter patient app (Android) |
| `clinic-web` | React + TypeScript website for clinic staff, doctors and the CareLink admin |
| `backend/backend` | Spring Boot 4 (Java 21) API shared by the app and the website |
| `ocr-service` | Local PaddleOCR service that reads text from uploaded medical reports |
| `docs` | API list, architecture notes and setup guides |

Firebase Authentication handles sign-in for everyone. Supabase provides the PostgreSQL database and private file storage; only the backend talks to it. Gemini (symptom check) and Stripe (card payments, test mode) are called from the backend only.

## One-click start (Windows)

Double-click `Start CareLink.cmd` in the project folder. It starts whichever of the OCR service, backend, Stripe webhook forwarding, clinic website, Android emulator and patient app are not already running, and writes logs to `.carelink-logs`.

Before the first run:

1. Install the OCR service's packages once (see [ocr-service/README.md](ocr-service/README.md)).
2. Create `backend/backend/.env` from `backend/backend/.env.example` and fill in the Supabase, Firebase and Gemini values. The backend reads `.env` (and `.env.local`) by itself.
3. Create `clinic-web/.env.local` from `clinic-web/.env.example` and set the Firebase web API key.

Never commit `.env` files or put secrets in `.env.example` or in `VITE_` variables.

## Running each part by hand

Backend (database changes are applied by Flyway at startup, `src/main/resources/db/migration`):

```powershell
Set-Location .\backend\backend
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run
```

The API starts at `http://localhost:8080`.

Clinic website:

```powershell
Set-Location .\clinic-web
npm install
npm run test
npm run dev
```

Open `http://localhost:5173/clinic/login`. New clinics register at `/clinic/register`; the admin signs in at `/admin/login`.

Patient app and OCR service: see [app/README.md](app/README.md) and [ocr-service/README.md](ocr-service/README.md).

## Prerequisites

- Java 21, Node.js 24 LTS, Flutter (stable), Python 3.11 for the OCR service, and Android Studio with a Pixel 7 emulator.
- Firebase project `ai-doctor-appointment-fyp` with Email/Password sign-in enabled, and a Firebase Admin service-account JSON kept outside this folder.
- Supabase private storage buckets `clinic-credentials` and `medical-reports`.
- Optional: the Stripe CLI to forward test payments to the backend.

## More detail

- [docs/api_contract.md](docs/api_contract.md): every backend endpoint.
- [docs/identity_setup.md](docs/identity_setup.md): Firebase sign-in setup.
- [docs/admin_setup.md](docs/admin_setup.md): creating the CareLink admin account.
- [docs/system_architecture.md](docs/system_architecture.md): how the parts fit together.

Use only made-up patient and clinic data during development.
