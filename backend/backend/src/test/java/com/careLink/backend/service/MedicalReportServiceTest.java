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
    private final MedicalReportProcessingService processing = mock(MedicalReportProcessingService.class);
    private final MedicalReportService service = new MedicalReportService(
            reports, patients, storage, processing);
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
        var response = service.upload(principal, file, "Blood test", "CareLink Clinic",
                LocalDate.now(), "Lab results", true);

        assertEquals("PROCESSING", response.status());
        verify(storage).upload(principal.uid(), file);
        verify(processing).process(response.id(), "Blood test", "CareLink Clinic", LocalDate.now(), "Lab results");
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
        verify(processing).process(response.id(), null, null, null, null);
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
