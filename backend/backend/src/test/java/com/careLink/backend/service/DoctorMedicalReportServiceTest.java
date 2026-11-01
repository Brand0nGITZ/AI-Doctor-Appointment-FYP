package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.MedicalReportRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DoctorMedicalReportServiceTest {
    ClinicAccessService access = mock(ClinicAccessService.class);
    AppointmentRepository appointments = mock(AppointmentRepository.class);
    MedicalReportRepository reports = mock(MedicalReportRepository.class);
    MedicalReportStorageService storage = mock(MedicalReportStorageService.class);
    DoctorMedicalReportService service = new DoctorMedicalReportService(access, appointments, reports, storage);
    ClinicPrincipal principal = new ClinicPrincipal("doctor-uid", "doctor@clinic.my");
    Clinic clinic = new Clinic("Clinic", "REG-REPORT", "+60377882211", "clinic@example.com", "Address", "City",
            "State", "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
    ClinicStaff doctor = new ClinicStaff(new AppUser("doctor-uid", "doctor@clinic.my", "Dr Lee", "+6012"), clinic, "DOCTOR");
    PatientRecord patientRecord = mock(PatientRecord.class);
    Appointment appointment;

    @BeforeEach
    void setup() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        ClinicPatient patient = new ClinicPatient(clinic, "PT-1", "Patient One", "+60123456789", "900101-10-1234",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        patient.linkPatientRecord(patientRecord);
        appointment = new Appointment(clinic, patient, null, doctor, "Dr Lee", LocalDate.now(), LocalTime.of(10, 0),
                LocalTime.of(10, 20), "ONLINE", "Review results", 1, null);
        appointment.approve(doctor.getUser());
        when(patientRecord.getId()).thenReturn(42L);
        when(access.verifiedDoctorMembership(principal, true)).thenReturn(doctor);
        when(appointments.findByIdAndClinicIdAndDoctorStaffId(appointment.getId(), clinic.getId(), doctor.getId()))
                .thenReturn(Optional.of(appointment));
    }

    @Test
    void assignedDoctorCanListReportsOnlyDuringConsultation() {
        appointment.startConsultation();
        MedicalReport report = mock(MedicalReport.class);
        when(report.getId()).thenReturn(UUID.randomUUID());
        when(report.getTitle()).thenReturn("Blood test");
        when(report.getProvider()).thenReturn("Hospital Lab");
        when(report.getReportDate()).thenReturn(LocalDate.now());
        when(report.getCategory()).thenReturn("LAB_RESULT");
        when(report.getOriginalFilename()).thenReturn("result.pdf");
        when(report.getContentType()).thenReturn("application/pdf");
        when(report.getProcessingStatus()).thenReturn("READY");
        when(report.getCreatedAt()).thenReturn(Instant.now());
        when(reports.findAllByPatientIdOrderByReportDateDescCreatedAtDesc(42L)).thenReturn(List.of(report));

        var result = service.list(principal, appointment.getId());

        assertEquals(1, result.size());
        assertEquals("Blood test", result.getFirst().title());
    }

    @Test
    void reportsAreBlockedBeforeConsultationStarts() {
        ApiException error = assertThrows(ApiException.class, () -> service.list(principal, appointment.getId()));
        assertEquals(403, error.getStatus().value());
    }

    @Test
    void reportsAreBlockedAfterConsultationIsCompleted() {
        appointment.startConsultation();
        appointment.complete();

        ApiException error = assertThrows(ApiException.class, () -> service.list(principal, appointment.getId()));

        assertEquals(403, error.getStatus().value());
    }

    @Test
    void anotherDoctorsAppointmentIsNotExposed() {
        when(appointments.findByIdAndClinicIdAndDoctorStaffId(appointment.getId(), clinic.getId(), doctor.getId()))
                .thenReturn(Optional.empty());
        assertEquals(404, assertThrows(ApiException.class, () -> service.list(principal, appointment.getId()))
                .getStatus().value());
    }

    @Test
    void protectedFileIsDownloadedOnlyForTheConsultingPatient() {
        appointment.startConsultation();
        UUID reportId = UUID.randomUUID();
        MedicalReport report = mock(MedicalReport.class);
        when(report.getObjectPath()).thenReturn("patients/uid/reports/report.pdf");
        when(report.getContentType()).thenReturn("application/pdf");
        when(report.getOriginalFilename()).thenReturn("report.pdf");
        when(reports.findByIdAndPatientId(reportId, 42L)).thenReturn(Optional.of(report));
        when(storage.download(report.getObjectPath())).thenReturn(new byte[] {1, 2, 3});

        var result = service.file(principal, appointment.getId(), reportId);

        assertArrayEquals(new byte[] {1, 2, 3}, result.content());
        assertEquals("report.pdf", result.filename());
    }

    @Test
    void adminRoleCannotUseDoctorReportEndpoint() {
        when(access.verifiedDoctorMembership(principal, true))
                .thenThrow(new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "Doctor access is required."));
        assertEquals(403, assertThrows(ApiException.class, () -> service.list(principal, appointment.getId()))
                .getStatus().value());
    }
}
