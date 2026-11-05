package com.careLink.backend.service;

import com.careLink.backend.entity.MedicalReport;
import com.careLink.backend.repository.MedicalReportRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MedicalReportProcessingService {
    private static final Pattern REPORT_DATE = Pattern.compile(
            "\\b(\\d{1,2}[/-]\\d{1,2}[/-]\\d{4}|\\d{4}-\\d{2}-\\d{2})\\b");

    private final MedicalReportRepository reports;
    private final MedicalReportStorageService storage;
    private final OcrProcessor ocr;
    private final MedicalDocumentValidator validator;
    private final MedicalDataExtractor extractor;

    public MedicalReportProcessingService(MedicalReportRepository reports, MedicalReportStorageService storage,
            OcrProcessor ocr, MedicalDocumentValidator validator, MedicalDataExtractor extractor) {
        this.reports = reports;
        this.storage = storage;
        this.ocr = ocr;
        this.validator = validator;
        this.extractor = extractor;
    }

    @Async
    @Transactional
    public void process(UUID reportId, String requestedTitle, String requestedProvider,
            LocalDate requestedDate, String requestedCategory) {
        MedicalReport report = reports.findById(reportId).orElse(null);
        if (report == null || !"PROCESSING".equals(report.getProcessingStatus())) return;
        try {
            OcrProcessor.Result result = ocr.extract(report.getOriginalFilename(), report.getContentType(),
                    storage.download(report.getObjectPath()));
            String category = valueOr(requestedCategory, inferCategory(result.text()));
            String provider = valueOr(requestedProvider, inferProvider(result.text()));
            LocalDate date = requestedDate == null ? inferReportDate(result.text()) : requestedDate;
            String title = valueOr(requestedTitle,
                    inferTitle(category, report.getOriginalFilename(), result.text()));
            MedicalDocumentValidator.ValidationResult validation = validator.validate(category, result.text());
            if (!validation.accepted()) {
                report.fail(validation.message());
                return;
            }
            report.complete(title, provider, date, category, result.text(),
                    extractor.extract(category, result.text(), result.structuredData()));
        } catch (Exception exception) {
            report.fail("OCR could not finish reading this document. Try a clear, well-lit image of one page.");
        }
    }

    private String inferCategory(String text) {
        String normalized = Objects.requireNonNullElse(text, "").toLowerCase(Locale.ROOT);
        if (containsAny(normalized, "haemoglobin", "hemoglobin", "platelet", "reference value", "blood cell", "laboratory report"))
            return "Lab results";
        if (containsAny(normalized, "radiology", "x-ray", "ultrasound", "mri", "ct scan", "impression"))
            return "Imaging";
        if (containsAny(normalized, "prescription", "dosage", "tablet", "capsule", "medication"))
            return "Prescriptions";
        if (containsAny(normalized, "medical certificate", "medical leave", "sick leave", "unfit"))
            return "Medical certificate";
        return "Other";
    }

    private String inferProvider(String text) {
        for (String line : Objects.requireNonNullElse(text, "").split("\\R")) {
            String cleaned = line.replaceAll("\\s+", " ").trim();
            String lower = cleaned.toLowerCase(Locale.ROOT);
            if (!cleaned.isEmpty() && containsAny(lower, "clinic", "klinik", "hospital", "laborator", "medical centre", "medical center"))
                return cleaned.substring(0, Math.min(cleaned.length(), 200));
        }
        return "Provider detected from uploaded report";
    }

    private LocalDate inferReportDate(String text) {
        Matcher matcher = REPORT_DATE.matcher(Objects.requireNonNullElse(text, ""));
        LocalDate latest = null;
        while (matcher.find()) {
            try {
                String value = matcher.group(1);
                LocalDate parsed = value.contains("-") && value.indexOf('-') == 4
                        ? LocalDate.parse(value)
                        : LocalDate.parse(value.replace('-', '/'), DateTimeFormatter.ofPattern("d/M/uuuu"));
                if (!parsed.isAfter(LocalDate.now()) && (latest == null || parsed.isAfter(latest))) latest = parsed;
            } catch (DateTimeParseException ignored) {
                // Keep looking for another report date.
            }
        }
        return latest == null ? LocalDate.now() : latest;
    }

    private String inferTitle(String category, String originalName, String text) {
        String normalized = Objects.requireNonNullElse(text, "").toLowerCase(Locale.ROOT);
        if ("Lab results".equals(category)
                && containsAny(normalized, "haemoglobin", "hemoglobin", "platelet", "white blood cell"))
            return "Full blood count";
        String filename = originalName.replaceFirst("(?i)\\.(pdf|png|jpe?g)$", "")
                .replaceAll("[_-]+", " ").trim();
        return filename.isEmpty() ? category : filename.substring(0, Math.min(filename.length(), 200));
    }

    private String valueOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private boolean containsAny(String text, String... values) {
        return Arrays.stream(values).anyMatch(text::contains);
    }
}
