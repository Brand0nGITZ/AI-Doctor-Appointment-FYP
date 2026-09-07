# CareLink PaddleOCR service

This local service extracts text from patient-uploaded PDF, JPEG, and PNG medical reports. Files are processed from a temporary path and deleted immediately after inference.

## Windows setup

```powershell
cd C:\Users\admin\AI-Doctor-Appointment-FYP\ocr-service
py -3.11 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install --upgrade pip
python -m pip install -r requirements.txt
python -m uvicorn app:app --host 127.0.0.1 --port 8001
```

The first OCR request downloads the PaddleOCR model and can take longer than later requests. Check the service with `http://localhost:8001/health`.

Do not log uploaded files or extracted medical text. This prototype uses CPU inference and does not send documents to Gemini or another hosted AI model.
