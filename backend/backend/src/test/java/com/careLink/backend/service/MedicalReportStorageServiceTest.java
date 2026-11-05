package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.careLink.backend.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.client.HttpClientErrorException;

class MedicalReportStorageServiceTest {
    private final MedicalReportStorageService storage = new MedicalReportStorageService(
            "https://example.supabase.co", "test-service-key", "medical-reports");

    @Test
    void treatsAnAlreadyMissingFileAsDeleted() {
        var notFound = HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", HttpHeaders.EMPTY, new byte[0], null);
        var supabaseNotFound = HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "Bad Request", HttpHeaders.EMPTY,
                "{\"statusCode\":\"404\",\"error\":\"not_found\"}".getBytes(), null);
        var otherBadRequest = HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "Bad Request", HttpHeaders.EMPTY,
                "{\"error\":\"invalid\"}".getBytes(), null);
        var forbidden = HttpClientErrorException.create(HttpStatus.FORBIDDEN, "Forbidden", HttpHeaders.EMPTY, new byte[0], null);

        assertTrue(MedicalReportStorageService.isMissingObject(notFound));
        assertTrue(MedicalReportStorageService.isMissingObject(supabaseNotFound));
        assertFalse(MedicalReportStorageService.isMissingObject(otherBadRequest));
        assertFalse(MedicalReportStorageService.isMissingObject(forbidden));
    }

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
