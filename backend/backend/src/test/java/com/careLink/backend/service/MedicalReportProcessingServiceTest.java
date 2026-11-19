package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.MedicalReport;
import com.careLink.backend.entity.PatientRecord;
import com.careLink.backend.repository.MedicalReportRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class MedicalReportProcessingServiceTest {
    private final MedicalReportRepository reports = mock(MedicalReportRepository.class);
    private final MedicalReportStorageService storage = mock(MedicalReportStorageService.class);
    private final OcrProcessor ocr = mock(OcrProcessor.class);
    private final MedicalDocumentValidator validator = mock(MedicalDocumentValidator.class);
    private final MedicalDataExtractor extractor = mock(MedicalDataExtractor.class);
    private final MedicalReportProcessingService service = new MedicalReportProcessingService(
            reports, storage, ocr, validator, extractor,
            new TransactionTemplate(mock(PlatformTransactionManager.class)));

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
        assertEquals("report", report.getTitle());
        assertEquals("KLINIK MEDIVIRON (BANDAR PUTERI)", report.getProvider());
        assertEquals(LocalDate.of(2023, 10, 3), report.getReportDate());
        assertEquals("Lab results", report.getCategory());
    }

    @Test
    void readsTwoDigitYearDatesAndKeepsTheUploadedName() {
        MedicalReport report = new MedicalReport(mock(PatientRecord.class), "Report2026", "Detecting clinic or laboratory…",
                LocalDate.of(2026, 11, 19), "Other", "Report2026.png", "image/png", 1200, "patients/p/report.png");
        String text = "innoquest Laboratory Report\nDOB : 09/12/64 Sex : Male\nCollected : 07/07/26 10:20 Lab No. : 26-1674949\n"
                + "Report Printed : 08/07/26 17:11\nHaemoglobin 148 g/L (130-170)\nPlatelets 305";
        when(reports.findById(report.getId())).thenReturn(Optional.of(report));
        when(storage.download(report.getObjectPath())).thenReturn(new byte[] {1});
        when(ocr.extract(any(), any(), any())).thenReturn(new OcrProcessor.Result(text, "{}"));
        when(validator.validate(any(), any())).thenReturn(new MedicalDocumentValidator.ValidationResult(true, "ok"));
        when(extractor.extract(any(), any(), any())).thenReturn("{\"values\":[]}");

        service.process(report.getId(), null, null, null, null);

        assertEquals(LocalDate.of(2026, 7, 8), report.getReportDate());
        assertEquals("Report2026", report.getTitle());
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

    private MedicalReport processingReport() {
        return new MedicalReport(mock(PatientRecord.class), "report", "Detecting clinic or laboratory…",
                LocalDate.of(2026, 11, 5), "Other", "report.png", "image/png", 1200, "patients/p/report.png");
    }

    @Test
    void takesProviderFromAnOcrCellInsteadOfAMergedContactRow() {
        MedicalReport report = processingReport();
        String text = "Fax No.03-58893639 H/P:016-3110933 Laboratories\n"
                + "Email: klinik@example.com LABORATORY REPORT\nKLINIK MEDIVIRON (BANDAR PUTERI) IC No / Passport\n"
                + "GMVPF: GENERAL SCREENING PACKAGE MEDIVIRON: FEMALE\nGlucose 5.6";
        when(reports.findById(report.getId())).thenReturn(Optional.of(report));
        when(storage.download(report.getObjectPath())).thenReturn(new byte[] {1});
        when(ocr.extract(any(), any(), any())).thenReturn(new OcrProcessor.Result(text, "{}"));
        when(validator.validate(any(), any())).thenReturn(new MedicalDocumentValidator.ValidationResult(true, "ok"));
        when(extractor.extract(any(), any(), any())).thenReturn("{\"values\":[]}");
        when(extractor.cellTexts("{}")).thenReturn(java.util.List.of(
                "Fax No.03-58893639 H/P:016-3110933", "Laboratories", "Email: klinik@example.com",
                "LABORATORY REPORT", "KLINIK MEDIVIRON (BANDAR PUTERI)", "IC No / Passport"));

        service.process(report.getId(), null, null, null, "Lab results");

        assertEquals("KLINIK MEDIVIRON (BANDAR PUTERI)", report.getProvider());
        assertEquals("report", report.getTitle());
    }

    @Test
    void doesNotTouchAReportDeletedWhileOcrWasRunning() {
        MedicalReport report = processingReport();
        when(reports.findById(report.getId())).thenReturn(Optional.of(report), Optional.empty());
        when(storage.download(report.getObjectPath())).thenReturn(new byte[] {1});
        when(ocr.extract(any(), any(), any())).thenReturn(new OcrProcessor.Result("text", "{}"));
        when(validator.validate(any(), any())).thenReturn(new MedicalDocumentValidator.ValidationResult(true, "ok"));

        service.process(report.getId(), null, null, null, null);

        assertEquals("PROCESSING", report.getProcessingStatus());
        assertNull(report.getExtractedData());
        verify(reports, never()).save(any());
    }

    @Test
    void failedReportDoesNotKeepThePlaceholderProvider() {
        MedicalReport report = processingReport();
        when(reports.findById(report.getId())).thenReturn(Optional.of(report));
        when(storage.download(report.getObjectPath())).thenThrow(new IllegalStateException("offline"));

        service.process(report.getId(), null, null, null, null);

        assertEquals("Provider not detected", report.getProvider());
    }

    @Test
    void reportsInterruptedByARestartStopProcessing() {
        service.failInterruptedReports();

        verify(reports).failUnfinished(anyString(), eq("Detecting clinic or laboratory…"),
                eq("Provider not detected"), any());
    }
}
