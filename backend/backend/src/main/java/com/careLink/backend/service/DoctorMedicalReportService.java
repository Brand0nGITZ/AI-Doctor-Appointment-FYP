package com.careLink.backend.service;

import com.careLink.backend.dto.MedicalReportResponse;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.MedicalReportRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DoctorMedicalReportService {
    private final ClinicAccessService access;
    private final AppointmentRepository appointments;
    private final MedicalReportRepository reports;
    private final MedicalReportStorageService storage;

    public DoctorMedicalReportService(ClinicAccessService access, AppointmentRepository appointments,
                                      MedicalReportRepository reports, MedicalReportStorageService storage) {
        this.access = access;
        this.appointments = appointments;
        this.reports = reports;
        this.storage = storage;
    }

    @Transactional(readOnly = true)
    public List<MedicalReportResponse> list(ClinicPrincipal principal, UUID appointmentId) {
        PatientRecord patient = activeConsultation(principal, appointmentId).getPatient().getPatientRecord();
        if (patient == null) return List.of();
        return reports.findAllByPatientIdOrderByReportDateDescCreatedAtDesc(patient.getId()).stream()
                .map(MedicalReportResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ReportFile file(ClinicPrincipal principal, UUID appointmentId, UUID reportId) {
        PatientRecord patient = activeConsultation(principal, appointmentId).getPatient().getPatientRecord();
        if (patient == null) throw new ApiException(HttpStatus.NOT_FOUND, "Medical report was not found.");
        MedicalReport report = reports.findByIdAndPatientId(reportId, patient.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Medical report was not found."));
        return new ReportFile(storage.download(report.getObjectPath()), report.getContentType(), report.getOriginalFilename());
    }

    private Appointment activeConsultation(ClinicPrincipal principal, UUID appointmentId) {
        ClinicStaff doctor = access.verifiedDoctorMembership(principal, true);
        Appointment appointment = appointments.findByIdAndClinicIdAndDoctorStaffId(
                        appointmentId, doctor.getClinic().getId(), doctor.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assigned appointment was not found."));
        if (!"IN_CONSULTATION".equals(appointment.getStatus()))
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Medical reports are available only during the active consultation.");
        return appointment;
    }

    public record ReportFile(byte[] content, String contentType, String filename) {}
}
