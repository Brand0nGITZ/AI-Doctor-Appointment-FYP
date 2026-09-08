# Proof-of-concept medical document validation

CareLink does not verify a document against a government, hospital, laboratory, or medical council registry. The OCR workflow only decides whether an uploaded file is **structurally suitable for the selected demo category**.

## Acceptance rules

Every accepted document must:

1. Be a non-empty PDF, JPEG, or PNG no larger than 10 MB.
2. Contain at least 40 readable letters or numbers after OCR.
3. Include a recognizable date such as `07/09/2026` or `2026-09-07`.
4. Include an issuer signal such as clinic, hospital, laboratory, pharmacy, radiology, doctor, or `Dr.`.
5. Match at least two category-specific signal groups. Medical certificates require three groups.

Category signals:

- **Lab results:** laboratory/test wording, result/reference-range headings, and analytes or clinical values.
- **Imaging:** modality or radiology wording, findings, and impression/conclusion.
- **Prescriptions:** prescription/medication wording, dosage form, and administration frequency.
- **Medical certificate:** certificate title, patient label, medical-leave/unfit wording, and doctor/practitioner label.
- **Other:** patient/clinical/treatment wording and healthcare-provider wording.

The words `SAMPLE`, `DEMO`, and `NOT FOR CLINICAL USE` are deliberately allowed. They do not make a document invalid.

## Safe synthetic lab report

```text
DEMO - NOT FOR CLINICAL USE
CareLink Medical Laboratory
Report date: 07/09/2026
Patient: Sample Patient

Blood Test Result
Haemoglobin: 13.5 g/dL
Reference range: 12.0-16.0 g/dL
Platelet: 250 x10^9/L
```

## Safe synthetic medical certificate

```text
SAMPLE MEDICAL CERTIFICATE - NOT FOR CLINICAL USE
CareLink Demo Clinic
Date: 07/09/2026
Patient: Sample Patient

The patient is unfit for work and is granted medical leave for two days.

Dr. Demo Practitioner
Registration: MMC DEMO-1234
```

Use obviously fictional names and identifiers. Do not use a real doctor's name, registration number, signature, clinic stamp, patient name, IC number, diagnosis, or contact information.

## Meaning of an accepted result

An accepted result means only that OCR found enough expected structure for the FYP demonstration. The UI and report must describe it as `Structurally accepted for demo` or `OCR ready`, never `authentic`, `verified`, `legally valid`, or `approved by a doctor`.
