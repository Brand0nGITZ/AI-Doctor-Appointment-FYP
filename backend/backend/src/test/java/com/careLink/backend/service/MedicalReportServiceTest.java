package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.AppUser;
import com.careLink.backend.entity.MedicalReport;
import com.careLink.backend.entity.PatientRecord;
import com.careLink.backend.dto.MedicalReportValueUpdateRequest;
import com.careLink.backend.dto.MedicalReportValuesUpdateRequest;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.MedicalReportRepository;
import com.careLink.backend.repository.PatientRecordRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.json.JsonMapper;

class MedicalReportServiceTest {
    private final MedicalReportRepository reports = mock(MedicalReportRepository.class);
    private final PatientRecordRepository patients = mock(PatientRecordRepository.class);
    private final MedicalReportStorageService storage = mock(MedicalReportStorageService.class);
    private final MedicalReportProcessingService processing = mock(MedicalReportProcessingService.class);
    private final JsonMapper json = JsonMapper.builder().build();
    private final MedicalReportService service = new MedicalReportService(
            reports, patients, storage, processing, json);
    private final ClinicPrincipal principal = new ClinicPrincipal("patient-uid", "patient@example.com");

    @Test
    void uploadsOwnedReportAndStartsBackgroundOcr() {
        PatientRecord patient = activePatient();
        MockMultipartFile file = new MockMultipartFile(
                "file", "blood-test.png", "image/png", "image-content".getBytes());
        when(patients.findByAppUserFirebaseUid(principal.uid())).thenReturn(Optional.of(patient));
        when(storage.upload(principal.uid(), file)).thenReturn("patients/patient-uid/reports/report.png");
        when(storage.validateAndGetContentType(file)).thenReturn("image/png");
        when(reports.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        CompletableFuture<OcrProcessor.Result> reading = new CompletableFuture<>();
        when(processing.startReading("blood-test.png", "image/png", "image-content".getBytes())).thenReturn(reading);
        var response = service.upload(principal, file, "Blood test", "CareLink Clinic",
                LocalDate.now(), "Lab results", true);

        assertEquals("PROCESSING", response.status());
        // OCR starts on the uploaded bytes before the file is stored, so the two overlap.
        var order = inOrder(processing, storage);
        order.verify(processing).startReading("blood-test.png", "image/png", "image-content".getBytes());
        order.verify(storage).upload(principal.uid(), file);
        verify(processing).process(response.id(), reading, "Blood test", "CareLink Clinic", LocalDate.now(), "Lab results");
    }

    @Test
    void acceptsFileOnlyUploadAndQueuesMetadataDetection() {
        PatientRecord patient = activePatient();
        MockMultipartFile file = new MockMultipartFile(
                "file", "report.png", "image/png", "image-content".getBytes());
        when(patients.findByAppUserFirebaseUid(principal.uid())).thenReturn(Optional.of(patient));
        when(storage.upload(principal.uid(), file)).thenReturn("patients/patient-uid/reports/report.png");
        when(storage.validateAndGetContentType(file)).thenReturn("image/png");
        when(reports.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var response = service.upload(principal, file, null, null, null, null, true);

        assertEquals("PROCESSING", response.status());
        assertEquals("report", response.title());
        verify(processing).process(eq(response.id()), any(), isNull(), isNull(), isNull(), isNull());
    }

    @Test
    void rejectsAccessWithoutRegisteredPatient() {
        when(patients.findByAppUserFirebaseUid(principal.uid())).thenReturn(Optional.empty());

        ApiException exception = assertThrows(ApiException.class, () -> service.list(principal));

        assertEquals(403, exception.getStatus().value());
        verifyNoInteractions(reports, storage, processing);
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
        verifyNoInteractions(storage, reports, processing);
    }

    @Test
    void patientCanCorrectOnlyLowConfidenceValueAndAuditMarkerIsStored() throws Exception {
        PatientRecord patient = activePatient();
        MedicalReport report = new MedicalReport(patient, "Blood test", "CareLink Clinic", LocalDate.now(),
                "Lab results", "report.png", "image/png", 100, "patients/p/report.png");
        report.complete("Haemoglobin 12.8", """
                {"values":[
                  {"name":"Haemoglobin","value":"12.8","unit":"g/dL","referenceRange":"11.5-15.5","confidence":72},
                  {"name":"Platelets","value":"274","confidence":97}
                ]}
                """);
        when(patients.findByAppUserFirebaseUid(principal.uid())).thenReturn(Optional.of(patient));
        when(reports.findByIdAndPatientId(report.getId(), patient.getId())).thenReturn(Optional.of(report));

        var response = service.updateValues(principal, report.getId(), new MedicalReportValuesUpdateRequest(
                java.util.List.of(new MedicalReportValueUpdateRequest("Haemoglobin", "13.1"))));

        var saved = json.readTree(response.extractedData()).path("values").get(0);
        assertEquals("13.1", saved.path("value").asText());
        assertTrue(saved.path("manuallyEdited").asBoolean());
        assertEquals("NORMAL", saved.path("flag").asText());

        ApiException error = assertThrows(ApiException.class,
                () -> service.updateValues(principal, report.getId(), new MedicalReportValuesUpdateRequest(
                        java.util.List.of(new MedicalReportValueUpdateRequest("Platelets", "280")))));
        assertEquals(400, error.getStatus().value());
    }

    @Test
    void correctionReEvaluatesOneSidedRangesAndReplacesTheOldFlag() throws Exception {
        PatientRecord patient = activePatient();
        MedicalReport report = new MedicalReport(patient, "Lipids", "CareLink Clinic", LocalDate.now(),
                "Lab results", "report.png", "image/png", 100, "patients/p/report.png");
        report.complete("text", """
                {"values":[
                  {"name":"Total cholesterol","value":"5.82","referenceRange":"<5.20","confidence":61,"flag":"HIGH"},
                  {"name":"Hep. Bs Ag","value":"Non-Reactive","confidence":40},
                  {"name":"Glucose","value":"5.6","confidence":70,"flag":"NORMAL"},
                  {"name":"Unscored","value":"1.0"}
                ]}
                """);
        when(patients.findByAppUserFirebaseUid(principal.uid())).thenReturn(Optional.of(patient));
        when(reports.findByIdAndPatientId(report.getId(), patient.getId())).thenReturn(Optional.of(report));

        var response = service.updateValues(principal, report.getId(), new MedicalReportValuesUpdateRequest(java.util.List.of(
                new MedicalReportValueUpdateRequest("Total cholesterol", "4.82"),
                new MedicalReportValueUpdateRequest("Hep. Bs Ag", "Reactive"),
                new MedicalReportValueUpdateRequest("Glucose", "5.7"))));

        var values = json.readTree(response.extractedData()).path("values");
        assertEquals("NORMAL", values.get(0).path("flag").asText());
        assertTrue(values.get(0).path("manuallyEdited").asBoolean());
        assertEquals("Reactive", values.get(1).path("value").asText());
        assertFalse(values.get(2).has("flag"), "a flag that cannot be re-evaluated must not stay on the edited value");

        ApiException wrongType = assertThrows(ApiException.class, () -> service.updateValues(principal, report.getId(),
                new MedicalReportValuesUpdateRequest(java.util.List.of(
                        new MedicalReportValueUpdateRequest("Glucose", "Positive")))));
        assertEquals(400, wrongType.getStatus().value());

        ApiException unscored = assertThrows(ApiException.class, () -> service.updateValues(principal, report.getId(),
                new MedicalReportValuesUpdateRequest(java.util.List.of(
                        new MedicalReportValueUpdateRequest("Unscored", "2.0")))));
        assertEquals(400, unscored.getStatus().value());

        var editedAgain = service.updateValues(principal, report.getId(), new MedicalReportValuesUpdateRequest(
                java.util.List.of(new MedicalReportValueUpdateRequest("Total cholesterol", "6.10"))));
        assertEquals("HIGH", json.readTree(editedAgain.extractedData()).path("values").get(0).path("flag").asText());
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
