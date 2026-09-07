package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MedicalReportService {
    private static final Set<String> CATEGORIES = Set.of("Lab results", "Imaging", "Prescriptions", "Other");
    private final MedicalReportRepository reports;
    private final PatientRecordRepository patients;
    private final MedicalReportStorageService storage;
    private final OcrProcessor ocr;

    public MedicalReportService(MedicalReportRepository reports, PatientRecordRepository patients,
            MedicalReportStorageService storage, OcrProcessor ocr) {
        this.reports = reports;
        this.patients = patients;
        this.storage = storage;
        this.ocr = ocr;
    }

    @Transactional(readOnly = true)
    public List<MedicalReportResponse> list(ClinicPrincipal principal) {
        PatientRecord patient = requirePatient(principal);
        return reports.findAllByPatientIdOrderByReportDateDescCreatedAtDesc(patient.getId())
                .stream().map(MedicalReportResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public MedicalReportResponse get(ClinicPrincipal principal, UUID id) {
        return MedicalReportResponse.from(owned(principal, id));
    }

    @Transactional
    public MedicalReportResponse upload(ClinicPrincipal principal, MultipartFile file, String title,
            String provider, LocalDate reportDate, String category) {
        PatientRecord patient = requirePatient(principal);
        validateMetadata(title, provider, reportDate, category);
        String originalName = Optional.ofNullable(file.getOriginalFilename()).filter(name -> !name.isBlank())
                .orElse("medical-report");
        String path = storage.upload(principal.uid(), file);
        String contentType = storage.contentType(file);
        MedicalReport report = reports.save(new MedicalReport(patient, title, provider, reportDate, category,
                originalName, contentType,
                file.getSize(), path));
        try {
            OcrProcessor.Result result = ocr.extract(originalName, report.getContentType(), file.getBytes());
            report.complete(result.text(), result.structuredData());
        } catch (Exception exception) {
            report.fail("Text extraction is unavailable, but the original report was saved securely.");
        }
        return MedicalReportResponse.from(report);
    }

    @Transactional
    public MedicalReportResponse update(ClinicPrincipal principal, UUID id, MedicalReportUpdateRequest request) {
        MedicalReport report = owned(principal, id);
        report.updateMetadata(request.title(), request.provider(), request.reportDate(), request.category());
        return MedicalReportResponse.from(report);
    }

    @Transactional
    public void delete(ClinicPrincipal principal, UUID id) {
        MedicalReport report = owned(principal, id);
        storage.delete(report.getObjectPath());
        reports.delete(report);
    }

    private MedicalReport owned(ClinicPrincipal principal, UUID id) {
        PatientRecord patient = requirePatient(principal);
        return reports.findByIdAndPatientId(id, patient.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Medical report was not found."));
    }

    private PatientRecord requirePatient(ClinicPrincipal principal) {
        if (principal == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "A valid Firebase ID token is required.");
        PatientRecord patient = patients.findByAppUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "A registered patient account is required."));
        if (!"ACTIVE".equals(patient.getAccountStatus()) || !patient.getAppUser().isActive())
            throw new ApiException(HttpStatus.FORBIDDEN, "This patient account is disabled.");
        return patient;
    }

    private void validateMetadata(String title, String provider, LocalDate reportDate, String category) {
        if (title == null || title.isBlank() || title.length() > 200)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a report title of up to 200 characters.");
        if (provider == null || provider.isBlank() || provider.length() > 200)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter the healthcare provider.");
        if (reportDate == null || reportDate.isAfter(LocalDate.now()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid report date.");
        if (!CATEGORIES.contains(category))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid report category.");
    }
}
