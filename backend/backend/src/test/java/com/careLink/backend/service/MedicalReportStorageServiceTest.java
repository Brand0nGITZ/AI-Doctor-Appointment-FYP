package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.careLink.backend.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class MedicalReportStorageServiceTest {
    private final MedicalReportStorageService storage = new MedicalReportStorageService(
            "https://example.supabase.co", "test-service-key", "medical-reports");

    @Test
    void acceptsARealPngSignature() {
        byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        var file = new MockMultipartFile("file", "report.png", "image/png", png);

        assertEquals("image/png", storage.validateAndGetContentType(file));
    }

    @Test
    void rejectsAnExecutableRenamedAsAnImage() {
        var file = new MockMultipartFile("file", "report.png", "image/png", "MZ executable".getBytes());

        ApiException error = assertThrows(ApiException.class, () -> storage.validateAndGetContentType(file));

        assertEquals(400, error.getStatus().value());
    }
}
