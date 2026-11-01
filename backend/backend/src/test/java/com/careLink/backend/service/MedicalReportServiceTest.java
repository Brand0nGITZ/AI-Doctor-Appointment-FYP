package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.AppUser;
import com.careLink.backend.entity.PatientRecord;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.MedicalReportRepository;
import com.careLink.backend.repository.PatientRecordRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class MedicalReportServiceTest {
    private final MedicalReportRepository reports = mock(MedicalReportRepository.class);
    private final PatientRecordRepository patients = mock(PatientRecordRepository.class);
    private final MedicalReportStorageService storage = mock(MedicalReportStorageService.class);
    private final OcrProcessor ocr = mock(OcrProcessor.class);
    private final MedicalDocumentValidator validator = mock(MedicalDocumentValidator.class);
    private final MedicalDataExtractor extractor = mock(MedicalDataExtractor.class);
    private final MedicalReportService service = new MedicalReportService(
            reports, patients, storage, ocr, validator, extractor);
    private final ClinicPrincipal principal = new ClinicPrincipal("patient-uid", "patient@example.com");

    @Test
    void uploadsOwnedReportAndStoresOcrResult() throws Exception {
        PatientRecord patient = activePatient();
        MockMultipartFile file = new MockMultipartFile(
                "file", "blood-test.png", "image/png", "image-content".getBytes());
        when(patients.findByAppUserFirebaseUid(principal.uid())).thenReturn(Optional.of(patient));
        when(storage.upload(principal.uid(), file)).thenReturn("patients/patient-uid/reports/report.png");
        when(storage.validateAndGetContentType(file)).thenReturn("image/png");
        when(reports.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(ocr.extract("blood-test.png", "image/png", file.getBytes()))
                .thenReturn(new OcrProcessor.Result("Haemoglobin 13.5 g/dL", "{\"pages\":[]}"));
        when(validator.validate("Lab results", "Haemoglobin 13.5 g/dL"))
                .thenReturn(new MedicalDocumentValidator.ValidationResult(true, "Accepted"));
        when(extractor.extract("Lab results", "Haemoglobin 13.5 g/dL", "{\"pages\":[]}"))
                .thenReturn("{\"values\":[]}");

        var response = service.upload(principal, file, "Blood test", "CareLink Clinic",
                LocalDate.now(), "Lab results", true);

        assertEquals("READY", response.status());
        assertEquals("Haemoglobin 13.5 g/dL", response.extractedText());
        verify(storage).upload(principal.uid(), file);
    }

    @Test
    void rejectsDocumentThatDoesNotMatchSelectedCategory() throws Exception {
        PatientRecord patient = activePatient();
        MockMultipartFile file = new MockMultipartFile(
                "file", "holiday-photo.png", "image/png", "image-content".getBytes());
        when(patients.findByAppUserFirebaseUid(principal.uid())).thenReturn(Optional.of(patient));
        when(storage.validateAndGetContentType(file)).thenReturn("image/png");
        when(ocr.extract("holiday-photo.png", "image/png", file.getBytes()))
                .thenReturn(new OcrProcessor.Result("A sunny beach with palm trees", "{}"));
        when(validator.validate("Lab results", "A sunny beach with palm trees"))
                .thenReturn(new MedicalDocumentValidator.ValidationResult(false, "Not a lab report"));

        ApiException exception = assertThrows(ApiException.class, () -> service.upload(principal, file,
                "Blood test", "Demo Clinic", LocalDate.now(), "Lab results", true));

        assertEquals(422, exception.getStatus().value());
        verify(storage, never()).upload(anyString(), any());
        verifyNoInteractions(reports);
    }

    @Test
    void rejectsAccessWithoutRegisteredPatient() {
        when(patients.findByAppUserFirebaseUid(principal.uid())).thenReturn(Optional.empty());

        ApiException exception = assertThrows(ApiException.class, () -> service.list(principal));

        assertEquals(403, exception.getStatus().value());
        verifyNoInteractions(reports, storage, ocr);
    }

    @Test
    void requiresExplicitConsentBeforeProcessingMedicalData() {
        PatientRecord patient = activePatient();
        when(patients.findByAppUserFirebaseUid(principal.uid())).thenReturn(Optional.of(patient));
        MockMultipartFile file = new MockMultipartFile(
                "file", "blood-test.png", "image/png", "image-content".getBytes());

        ApiException exception = assertThrows(ApiException.class, () -> service.upload(principal, file,
                "Blood test", "CareLink Clinic", LocalDate.now(), "Lab results", false));

        assertEquals(400, exception.getStatus().value());
        verifyNoInteractions(storage, ocr, reports, extractor);
    }

    private PatientRecord activePatient() {
        PatientRecord patient = mock(PatientRecord.class);
        AppUser user = mock(AppUser.class);
        when(patient.getId()).thenReturn(42L);
        when(patient.getAccountStatus()).thenReturn("ACTIVE");
        when(patient.getAppUser()).thenReturn(user);
        when(user.isActive()).thenReturn(true);
        return patient;
    }
}
