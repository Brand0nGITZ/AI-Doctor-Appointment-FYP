package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;

import com.careLink.backend.dto.MmcVerificationRequest;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MmcVerificationServiceTest {
    private static final String BASE = "https://merits.test";
    private static final String SEARCH_HTML = """
            <table><tbody><tr><td>1</td><td>DR MAYA TAN</td><td>UNIVERSITI MALAYA</td>
            <td><a onClick="ajaxLoadPhp('https://merits.test/viewDoctor/42/search', 'viewDoktor');">search</a></td>
            </tr></tbody></table>
            """;
    private static final String DETAIL_HTML = """
            <label for="DR MAYA TAN">Full Name</label>
            <label for="BACHELOR OF MEDICINE">Qualification</label>
            <label for="UNIVERSITI MALAYA">Graduated of</label>
            <label for="MMC-123">Full Registration Number</label>
            <table><thead><tr><th>No</th><th>APC YEAR</th><th>APC NO</th><th>Place of Practice (Principle)</th></tr></thead>
            <tbody><tr><td>1</td><td>2026</td><td>12345</td><td>CareLink Clinic</td></tr></tbody></table>
            """;

    @Test
    void verifiesExactRegistrationAndNormalizedDoctorName() {
        MmcVerificationService service = service(Map.of(
                BASE + "/search/registeredDoctor?tindakanSiasatan=4&full=MMC-123", SEARCH_HTML,
                BASE + "/viewDoctor/42/search", DETAIL_HTML));

        var result = service.verify(new MmcVerificationRequest("Dr. Maya Tan", "FULL", "MMC-123"));

        assertTrue(result.verified());
        assertEquals("VERIFIED", result.status());
        assertEquals("DR MAYA TAN", result.registeredName());
        assertEquals(2026, result.latestApcYear());
        assertEquals("CareLink Clinic", result.principalPlaceOfPractice());
    }

    @Test
    void reportsOfficialNameWithoutVerifyingMismatch() {
        MmcVerificationService service = service(Map.of(
                BASE + "/search/registeredDoctor?tindakanSiasatan=4&full=MMC-123", SEARCH_HTML,
                BASE + "/viewDoctor/42/search", DETAIL_HTML));

        var result = service.verify(new MmcVerificationRequest("Dr. Different Person", "FULL", "MMC-123"));

        assertFalse(result.verified());
        assertEquals("NAME_MISMATCH", result.status());
        assertEquals("DR MAYA TAN", result.registeredName());
    }

    @Test
    void reportsUnavailableInsteadOfCrashingWhenMmcCannotBeReached() {
        MmcVerificationService service = new MmcVerificationService(BASE,
                uri -> { throw new IOException("offline"); });

        var result = service.verify(new MmcVerificationRequest("Dr. Maya Tan", "FULL", "MMC-123"));

        assertFalse(result.verified());
        assertEquals("UNAVAILABLE", result.status());
    }

    private static MmcVerificationService service(Map<String, String> pages) {
        return new MmcVerificationService(BASE, (URI uri) -> {
            String page = pages.get(uri.toString());
            if (page == null) throw new IOException("Unexpected URL: " + uri);
            return page;
        });
    }
}
