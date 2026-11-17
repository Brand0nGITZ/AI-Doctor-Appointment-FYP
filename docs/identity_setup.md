# Firebase identity setup

Firebase Authentication is the only user authentication service for the patient app and clinic dashboard. Supabase provides PostgreSQL and Storage only. Clients never receive the Supabase service-role key and never query application tables directly.

## Runtime flow

1. Flutter creates or signs in the patient through Firebase Authentication.
2. Flutter sends the Firebase ID token to Spring Boot as `Authorization: Bearer <token>`.
3. Spring Boot verifies the token with Firebase Admin SDK, including revocation checks.
4. Spring Boot calls restricted Supabase RPCs using the server-only service-role key.
5. `app_users.firebase_uid` stores the canonical Firebase user ID and `patients.app_user_id` references `app_users.id`.

## Firebase project setup

Ask the Firebase project owner to add an Android app whose package name matches `app/android/app/build.gradle.kts`. Enable Email/Password under Firebase Authentication sign-in methods.

From `app`, run the official FlutterFire configuration workflow against the shared Firebase project:

```powershell
dart pub global activate flutterfire_cli
flutterfire configure
```

The verified Android configuration is stored in `google-services.json` and `app/lib/firebase_options.dart`. Launch the Android app normally:

```powershell
flutter run -d android
```

Do not put the Firebase Admin service-account JSON in the repository.

## Backend secrets

Create a Firebase service account from Firebase Console / Google Cloud IAM and store its JSON outside the repository. In the ignored `backend/backend/.env` file configure these (the full list is in `backend/backend/.env.example`):

```properties
SUPABASE_URL=https://YOUR_PROJECT_REF.supabase.co
SUPABASE_SERVICE_ROLE_KEY=your-server-only-service-role-key
FIREBASE_SERVICE_ACCOUNT_PATH=C:/secure/path/firebase-service-account.json
CLINIC_WEB_ORIGIN=http://localhost:5173
```

Never place `SUPABASE_SERVICE_ROLE_KEY` in Flutter, React, source control, screenshots, or chat. The old publishable key is not sufficient for backend-owned database writes.

## Database migration

Most tables are created by the backend's Flyway migrations (`backend/backend/src/main/resources/db/migration`). The patient sign-up functions are the exception: they live only in `supabase/migrations/20260905152144_firebase_patient_identity.sql`, which is already applied to the hosted project. Keep the `supabase` folder. The file:

- disables the old Supabase Auth signup trigger;
- adds `patients.app_user_id -> app_users.id`;
- keeps legacy Supabase-auth rows intact;
- provides transactional register/read/update patient RPCs;
- permits those RPCs only to `service_role`.

Patient IC remains `text` with `YYMMDD-SS-NNNN` validation, preserving values such as `070521-10-1234`.

## API contract

Firebase performs email/password registration and login directly. Spring Boot exposes:

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/api/v1/auth/register` | Synchronize a newly authenticated Firebase patient |
| GET | `/api/v1/auth/me` | Retrieve the Firebase user's patient profile |
| PATCH | `/api/v1/auth/me` | Update patient name and phone |

All three endpoints require a Firebase ID token. Passwords and Firebase refresh tokens are never sent to Spring Boot or Supabase.

## Verification

- Register in Flutter and confirm one Firebase Authentication user exists.
- Confirm matching `app_users.firebase_uid` and `patients.app_user_id` rows exist.
- Restart Flutter and confirm Firebase restores the session.
- Update the profile and confirm `app_users.full_name` and `phone` change.
- Revoke the Firebase session and confirm Spring Boot rejects the ID token.

Official references: [FlutterFire setup](https://firebase.google.com/docs/flutter/setup), [Firebase Admin setup](https://firebase.google.com/docs/admin/setup), and [ID-token verification](https://firebase.google.com/docs/auth/admin/verify-id-tokens).
