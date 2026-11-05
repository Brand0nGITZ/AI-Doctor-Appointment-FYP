package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.MedicalReport;
import com.careLink.backend.entity.PatientRecord;
import com.careLink.backend.repository.MedicalReportRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MedicalReportProcessingServiceTest {
    private final MedicalReportRepository reports = mock(MedicalReportRepository.class);
    private final MedicalReportStorageService storage = mock(MedicalReportStorageService.class);
    private final OcrProcessor ocr = mock(OcrProcessor.class);
    private final MedicalDocumentValidator validator = mock(MedicalDocumentValidator.class);
    private final MedicalDataExtractor extractor = mock(MedicalDataExtractor.class);
    private final MedicalReportProcessingService service = new MedicalReportProcessingService(
            reports, storage, ocr, validator, extractor);

    @Test
    void completesBackgroundOcrAndInfersReportMetadata() {
        MedicalReport report = new MedicalReport(mock(PatientRecord.class), "report",
                "Detecting clinic or laboratory…", LocalDate.of(2026, 11, 5), "Other",
                "report.png", "image/png", 1200, "patients/p/report.png");
        byte[] content = "image".getBytes();
        String text = "KLINIK MEDIVIRON (BANDAR PUTERI)\nReported 03/10/2023\nHaemoglobin 15.1 g/dL\nPlatelet 367";
        when(reports.findById(report.getId())).thenReturn(Optional.of(report));
        when(storage.download(report.getObjectPath())).thenReturn(content);
        when(ocr.extract(report.getOriginalFilename(), report.getContentType(), content))
                .thenReturn(new OcrProcessor.Result(text, "{\"pages\":[]}"));
        when(validator.validate("Lab results", text))
                .thenReturn(new MedicalDocumentValidator.ValidationResult(true, "Accepted"));
        when(extractor.extract("Lab results", text, "{\"pages\":[]}"))
                .thenReturn("{\"values\":[]}");

        service.process(report.getId(), null, null, null, null);

        assertEquals("READY", report.getProcessingStatus());
        assertEquals("Full blood count", report.getTitle());
        assertEquals("KLINIK MEDIVIRON (BANDAR PUTERI)", report.getProvider());
        assertEquals(LocalDate.of(2023, 10, 3), report.getReportDate());
        assertEquals("Lab results", report.getCategory());
    }

    @Test
    void recordsReadableFailureInsteadOfLeavingReportProcessingForever() {
        MedicalReport report = new MedicalReport(mock(PatientRecord.class), "report", "Detecting…",
                LocalDate.now(), "Other", "report.png", "image/png", 1200, "patients/p/report.png");
        when(reports.findById(report.getId())).thenReturn(Optional.of(report));
        when(storage.download(report.getObjectPath())).thenThrow(new IllegalStateException("offline"));

        service.process(report.getId(), null, null, null, null);

        assertEquals("FAILED", report.getProcessingStatus());
    }
}
