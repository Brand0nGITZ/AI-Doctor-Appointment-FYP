package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MedicalDocumentValidatorTest {
    private final MedicalDocumentValidator validator = new MedicalDocumentValidator();

    @Test
    void acceptsSyntheticLabReportWithExpectedStructure() {
        String text = """
                DEMO - NOT FOR CLINICAL USE
                CareLink Medical Laboratory
                Report date: 07/09/2026
                Patient: Sample Patient
                Blood Test Result
                Haemoglobin 13.5 g/dL
                Reference range 12.0-16.0 g/dL
                """;

        assertTrue(validator.validate("Lab results", text).accepted());
    }

    @Test
    void acceptsSyntheticMedicalCertificateWithoutRegistryVerification() {
        String text = """
                SAMPLE MEDICAL CERTIFICATE - NOT FOR CLINICAL USE
                CareLink Demo Clinic
                Date: 07/09/2026
                Patient: Sample Patient
                The patient is unfit for work and is granted medical leave for two days.
                Dr. Demo Practitioner, MMC DEMO-1234
                """;

        assertTrue(validator.validate("Medical certificate", text).accepted());
    }

    @Test
    void rejectsUnrelatedReadableImageText() {
        String text = "Holiday itinerary dated 07/09/2026 from Sunshine Travel Agency with hotel and flight details.";

        assertFalse(validator.validate("Prescriptions", text).accepted());
    }
}
