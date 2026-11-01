# CareLink patient app

Flutter patient application for CareLink. The Medical Records module uploads private PDF, JPEG, or PNG reports to the Spring Boot API and displays text extracted by the local PaddleOCR service.

## Run the OCR medical-report flow

Keep these three terminals open.

### 1. OCR service

```powershell
cd C:\Users\admin\AI-Doctor-Appointment-FYP\ocr-service
.\.venv\Scripts\python.exe -m uvicorn app:app --host 127.0.0.1 --port 8001
```

### 2. Spring Boot API

```powershell
cd C:\Users\admin\AI-Doctor-Appointment-FYP\backend\backend
.\mvnw.cmd spring-boot:run
```

Wait for `Started BackendApplication` on port 8080.

### 3. Flutter Android app

```powershell
cd C:\Users\admin\AI-Doctor-Appointment-FYP\app
flutter run -d emulator-5554
```

The Android emulator reaches the local API at `http://10.0.2.2:8080`. Sign in with a registered patient account, open **Records**, and choose **Upload Report**.

## Supported reports

- PDF, JPEG, and PNG
- Maximum size: 10 MB
- Categories: Lab results, Imaging, Prescriptions, Medical certificate, and Other

Reports and extracted text belong only to the authenticated patient. Original files are stored in the private Supabase `medical-reports` bucket.
The patient must explicitly confirm consent before OCR processing. Laboratory values are marked as unverified and must be compared with the original document; CareLink does not diagnose from OCR output.

## Checks

```powershell
flutter analyze
flutter test
```
