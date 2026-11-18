package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;

import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.VerificationStatus;
import com.careLink.backend.service.SsmDocumentReader.SsmDetails;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ClinicRegistrationAutomationTest {
    static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

    /** Roughly how OCR returns an SSM e-Info company profile: one row per printed line. */
    static final String COMPANY_PROFILE = """
            SURUHANJAYA SYARIKAT MALAYSIA
            COMPANIES COMMISSION OF MALAYSIA
            MAKLUMAT SYARIKAT / COMPANY INFORMATION
            Nama Syarikat / Company Name : KLINIK AMY FAMILY SDN. BHD.
            No. Pendaftaran / Registration No. : 202101012345 (1412345-A)
            Tarikh Diperbadankan : 15-03-2021
            Alamat Berdaftar / Registered Address :
            NO. 12, JALAN SS 2/55
            47300 PETALING JAYA
            SELANGOR
            Nama Pengarah / Director : AMY TAN MEI LING (880101-10-1234)
            """;

    static final String BUSINESS_CERTIFICATE = """
            SURUHANJAYA SYARIKAT MALAYSIA
            AKTA PENDAFTARAN PERNIAGAAN 1956
            Nama Perniagaan : KLINIK SUN
            No. Pendaftaran : 202303123456 (JM0912345-X)
            Alamat Utama Perniagaan : 25 JALAN BURMA, 10050 GEORGE TOWN, PULAU PINANG
            Pemilik : LEE SUN WEI
            Tarikh Luput : 31-12-2025
            """;

    static final String KKM_LICENCE = """
            KEMENTERIAN KESIHATAN MALAYSIA
            AKTA KEMUDAHAN DAN PERKHIDMATAN JAGAAN KESIHATAN SWASTA 1998 (AKTA 586)
            PERAKUAN PENDAFTARAN KLINIK PERUBATAN SWASTA
            Nama Klinik: KLINIK AMY FAMILY
            """;

    @Test
    void readsACompanyProfile() {
        SsmDetails details = SsmDocumentReader.read(COMPANY_PROFILE);

        assertTrue(details.looksLikeSsm());
        assertEquals("202101012345", details.registrationNumber());
        assertEquals("1412345-A", details.oldRegistrationNumber());
        assertEquals("KLINIK AMY FAMILY SDN. BHD.", details.entityName());
        assertEquals("NO. 12, JALAN SS 2/55", details.address());
        assertEquals("47300", details.postcode());
        assertEquals("PETALING JAYA", details.city());
        assertEquals("Selangor", details.state());
        assertEquals("AMY TAN MEI LING", details.ownerName());
    }

    @Test
    void readsABusinessCertificateWithItsExpiry() {
        SsmDetails details = SsmDocumentReader.read(BUSINESS_CERTIFICATE);

        assertEquals("202303123456", details.registrationNumber());
        assertEquals("JM0912345-X", details.oldRegistrationNumber());
        assertEquals("KLINIK SUN", details.entityName());
        assertEquals("10050", details.postcode());
        assertEquals("Penang", details.state());
        assertEquals("LEE SUN WEI", details.ownerName());
        assertEquals(LocalDate.of(2025, 12, 31), details.expiryDate());
    }

    @Test
    void aLabelGarbledByOcrStillGivesTheName() {
        assertEquals("KLINIK MESRA", SsmDocumentReader.read("SURUHANJAYA SYARIKAT MALAYSIA\nNama a Perniagaan : KLINIK MESRA").entityName());
    }

    @Test
    void aCityThatIsAlsoAStateIsStillRead() {
        SsmDetails details = SsmDocumentReader.read("""
                SURUHANJAYA SYARIKAT MALAYSIA
                Alamat Berdaftar :
                NO. 8, JALAN TELAWI 3, BANGSAR BARU
                59100 KUALA LUMPUR
                WILAYAH PERSEKUTUAN KUALA LUMPUR
                """);
        assertEquals("KUALA LUMPUR", details.city());
        assertEquals("Kuala Lumpur", details.state());
        assertEquals("NO. 8, JALAN TELAWI 3, BANGSAR BARU", details.address());
    }

    @Test
    void approvesWhenTheNumberMatchesAndTheLicenceIsAKkmCertificate() {
        var result = ClinicVerificationService.assess("Klinik Amy Family", "2021-01-012345", COMPANY_PROFILE, KKM_LICENCE, TODAY);

        assertTrue(result.passed(), () -> String.join("; ", result.problems()));
        assertTrue(result.notes().contains("SSM number 202101012345 matches the form."));
    }

    @Test
    void theOldStyleNumberAlsoMatches() {
        assertTrue(ClinicVerificationService.assess("Klinik Amy Family", "1412345-a", COMPANY_PROFILE, KKM_LICENCE, TODAY).passed());
    }

    @Test
    void holdsACertificateWhoseOldNumberAnotherClinicRegistered() {
        // Another clinic registered the old number; this application gives the new one, so submit could not catch it.
        var passed = ClinicVerificationService.assess("Klinik Amy Family", "202101012345", COMPANY_PROFILE, KKM_LICENCE, TODAY);
        var held = ClinicVerificationService.withRegisteredElsewhere(passed, number -> number.equals("1412345-A"));

        assertFalse(held.passed());
        assertEquals(List.of("The SSM certificate (1412345-A) is already registered to another CareLink clinic. Each clinic "
                + "can only register once. If this is your clinic, log in with the account that registered it."), held.problems());
        assertEquals(passed.notes(), held.notes());
    }

    @Test
    void aCertificateNoOtherClinicHasStillPasses() {
        var passed = ClinicVerificationService.assess("Klinik Amy Family", "202101012345", COMPANY_PROFILE, KKM_LICENCE, TODAY);
        assertTrue(ClinicVerificationService.withRegisteredElsewhere(passed, number -> false).passed());
    }

    @Test
    void holdsTheApplicationAndSaysWhyWhenDocumentsDoNotFit() {
        var wrongNumber = ClinicVerificationService.assess("Klinik Amy Family", "202101099999", COMPANY_PROFILE, KKM_LICENCE, TODAY);
        assertTrue(wrongNumber.problems().get(0).startsWith("The SSM number on the form (202101099999) does not match"));

        var expired = ClinicVerificationService.assess("Klinik Sun", "202303123456", BUSINESS_CERTIFICATE, KKM_LICENCE, TODAY);
        assertTrue(expired.problems().contains("The SSM business registration expired on 2025-12-31. Renew it with SSM and upload the new certificate."));

        var notSsm = ClinicVerificationService.assess("Klinik Amy Family", "202101012345", "Invoice for paracetamol 500 mg", KKM_LICENCE, TODAY);
        assertTrue(notSsm.problems().get(0).startsWith("The business registration file does not look like an SSM document."));

        // An SSM certificate uploaded in the licence slot is not a KKM licence.
        var swapped = ClinicVerificationService.assess("Klinik Amy Family", "202101012345", COMPANY_PROFILE, COMPANY_PROFILE, TODAY);
        assertTrue(swapped.problems().get(0).startsWith("The practice licence does not look like a KKM Certificate of Registration"));

        var noLicence = ClinicVerificationService.assess("Klinik Amy Family", "202101012345", COMPANY_PROFILE, null, TODAY);
        assertEquals(List.of("The medical practice licence (KKM Certificate of Registration under Act 586) is missing."), noLicence.problems());
    }

    @Test
    void emailsTheClinicAndOwnerWithTheListOfDocumentsNeeded() {
        Clinic clinic = new Clinic("Klinik Amy Family", "202101012345", "+60312345678", "admin@amyfamily.my", "12 Jalan SS 2/55",
                "Petaling Jaya", "Selangor", "47300", List.of("General Practice"), null, "Monday: 09:00-18:00", "ssm.pdf", "licence.pdf");
        clinic.recordOwner("Amy Tan", "Amy.Tan@example.com", "+60123456789");
        clinic.setVerificationStatus(VerificationStatus.ADDITIONAL_INFO, "The practice licence is missing.\nThe SSM number does not match.");

        var email = RegistrationEmailService.statusEmail(clinic, "https://portal.example/");

        assertEquals(List.of("admin@amyfamily.my", "amy.tan@example.com"), email.to());
        assertEquals("CareLink: documents needed for Klinik Amy Family", email.subject());
        assertTrue(email.body().startsWith("Dear Amy Tan,"));
        assertTrue(email.body().contains("- The practice licence is missing.\n- The SSM number does not match."));

        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        assertEquals("CareLink: Klinik Amy Family is registered", RegistrationEmailService.statusEmail(clinic, "x").subject());
    }
}
