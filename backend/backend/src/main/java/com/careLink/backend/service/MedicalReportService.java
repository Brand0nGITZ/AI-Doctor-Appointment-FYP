package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MedicalReportService {
    private static final Set<String> CATEGORIES = Set.of("Lab results", "Imaging", "Prescriptions", "Medical certificate", "Other");
    private final MedicalReportRepository reports;
    private final PatientRecordRepository patients;
    private final MedicalReportStorageService storage;
    private final MedicalReportProcessingService processing;
    private final JsonMapper json;

    public MedicalReportService(MedicalReportRepository reports, PatientRecordRepository patients,
            MedicalReportStorageService storage, MedicalReportProcessingService processing, JsonMapper json) {
        this.reports = reports;
        this.patients = patients;
        this.storage = storage;
        this.processing = processing;
        this.json = json;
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
            String provider, LocalDate reportDate, String category, boolean consentToProcess) {
        PatientRecord patient = requirePatient(principal);
        if (!consentToProcess)
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Confirm that this report belongs to you and that you consent to OCR processing.");
        String originalName = Optional.ofNullable(file.getOriginalFilename()).filter(name -> !name.isBlank())
                .orElse("medical-report");
        String contentType = storage.validateAndGetContentType(file);
        String initialCategory = valueOr(category, "Other");
        String initialProvider = valueOr(provider, "Detecting clinic or laboratory…");
        LocalDate initialDate = reportDate == null ? LocalDate.now() : reportDate;
        String initialTitle = valueOr(title, filenameTitle(originalName));
        validateMetadata(initialTitle, initialProvider, initialDate, initialCategory);
        // OCR reads the bytes while the file is stored, instead of after storing and downloading it again.
        CompletableFuture<OcrProcessor.Result> reading = processing.startReading(originalName, contentType, bytes(file));
        String path = storage.upload(principal.uid(), file);
        MedicalReport report = reports.save(new MedicalReport(patient, initialTitle, initialProvider, initialDate, initialCategory,
                originalName, contentType, file.getSize(), path));
        processAfterCommit(report.getId(), reading, title, provider, reportDate, category);
        return MedicalReportResponse.from(report);
    }

    private byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The medical report file could not be read.");
        }
    }

    @Transactional
    public MedicalReportResponse update(ClinicPrincipal principal, UUID id, MedicalReportUpdateRequest request) {
        MedicalReport report = owned(principal, id);
        report.updateMetadata(request.title(), request.provider(), request.reportDate(), request.category());
        return MedicalReportResponse.from(report);
    }

    @Transactional
    public MedicalReportResponse updateValues(ClinicPrincipal principal, UUID id,
            MedicalReportValuesUpdateRequest request) {
        MedicalReport report = owned(principal, id);
        if (!"READY".equals(report.getProcessingStatus()) || report.getExtractedData() == null)
            throw new ApiException(HttpStatus.CONFLICT, "OCR values are not ready to review.");
        try {
            ObjectNode root = (ObjectNode) json.readTree(report.getExtractedData());
            ArrayNode values = (ArrayNode) root.path("values");
            for (MedicalReportValueUpdateRequest edit : request.values()) {
                ObjectNode value = findValue(values, edit.name());
                if (value == null)
                    throw new ApiException(HttpStatus.BAD_REQUEST, "The selected OCR indicator was not found.");
                int confidence = value.path("confidence").asInt(100);
                boolean manuallyEdited = value.path("manuallyEdited").asBoolean(false);
                if (confidence >= 80 && !manuallyEdited)
                    throw new ApiException(HttpStatus.BAD_REQUEST,
                            "Only low-confidence OCR indicators can be corrected manually.");
                boolean numericResult = isNumericResult(value.path("value").asText());
                if (numericResult != isNumericResult(edit.value()))
                    throw new ApiException(HttpStatus.BAD_REQUEST, numericResult
                            ? "Enter a number for " + value.path("name").asText() + "."
                            : "Enter the result as printed for " + value.path("name").asText() + ".");
                value.put("value", edit.value());
                value.put("manuallyEdited", true);
                updateFlag(value);
            }
            report.updateExtractedData(json.writeValueAsString(root));
            return MedicalReportResponse.from(report);
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "OCR values could not be updated.");
        }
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

    private String filenameTitle(String originalName) {
        String value = originalName.replaceFirst("(?i)\\.(pdf|png|jpe?g)$", "")
                .replaceAll("[_-]+", " ").trim();
        return value.isEmpty() ? "Medical report" : value.substring(0, Math.min(value.length(), 200));
    }

    private String valueOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private ObjectNode findValue(ArrayNode values, String name) {
        for (JsonNode value : values)
            if (name.equalsIgnoreCase(value.path("name").asText()) && value instanceof ObjectNode object)
                return object;
        return null;
    }

    private void updateFlag(ObjectNode value) {
        String flag = LabResultFlag.evaluate(value.path("value").asText(), value.path("referenceRange").asText(null));
        if (flag == null) value.remove("flag");
        else value.put("flag", flag);
    }

    private boolean isNumericResult(String value) {
        return value.matches("[<>]?\\d+(?:\\.\\d+)?");
    }

    private void processAfterCommit(UUID reportId, CompletableFuture<OcrProcessor.Result> reading, String title,
            String provider, LocalDate reportDate, String category) {
        Runnable task = () -> processing.process(reportId, reading, title, provider, reportDate, category);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            task.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }

}
