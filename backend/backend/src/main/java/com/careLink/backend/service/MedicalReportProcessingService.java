package com.careLink.backend.service;

import com.careLink.backend.entity.MedicalReport;
import com.careLink.backend.repository.MedicalReportRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class MedicalReportProcessingService {
    private static final Logger log = LoggerFactory.getLogger(MedicalReportProcessingService.class);
    private static final String PROCESSING = "PROCESSING";
    private static final String DETECTING_PROVIDER = "Detecting clinic or laboratory…";
    private static final String UNKNOWN_PROVIDER = "Provider not detected";
    private static final Pattern REPORT_DATE = Pattern.compile(
            "\\b(\\d{1,2}[/-]\\d{1,2}[/-]\\d{4}|\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Pattern PROVIDER_NAME = Pattern.compile(
            "(?i)\\b(clinic|klinik|hospital|laborator(y|ies)|medical cent(re|er))\\b");
    /** Contact lines and form titles contain provider words without being the provider's name. */
    private static final Pattern NOT_PROVIDER_NAME = Pattern.compile(
            "(?i)@|\\d{5}|\\b(fax|tel|email|report|refer|verified|rev)\\b");
    private static final Pattern PANEL_TITLE = Pattern.compile(
            "(?i)^(?:[A-Z0-9]{2,12}\\s*:\\s*)?(.*\\b(?:package|panel|profile)\\b.*)$");

    private record Source(String filename, String contentType, String objectPath) {}

    private final MedicalReportRepository reports;
    private final MedicalReportStorageService storage;
    private final OcrProcessor ocr;
    private final MedicalDocumentValidator validator;
    private final MedicalDataExtractor extractor;
    private final TransactionTemplate transactions;

    public MedicalReportProcessingService(MedicalReportRepository reports, MedicalReportStorageService storage,
            OcrProcessor ocr, MedicalDocumentValidator validator, MedicalDataExtractor extractor,
            TransactionTemplate transactions) {
        this.reports = reports;
        this.storage = storage;
        this.ocr = ocr;
        this.validator = validator;
        this.extractor = extractor;
        this.transactions = transactions;
    }

    /** OCR runs outside a transaction: it can take minutes and the database pool is small. */
    @Async("medicalReportExecutor")
    public void process(UUID reportId, String requestedTitle, String requestedProvider,
            LocalDate requestedDate, String requestedCategory) {
        Source source = transactions.execute(status -> reports.findById(reportId)
                .filter(report -> PROCESSING.equals(report.getProcessingStatus()))
                .map(report -> new Source(report.getOriginalFilename(), report.getContentType(), report.getObjectPath()))
                .orElse(null));
        if (source == null) return;
        Consumer<MedicalReport> outcome;
        try {
            outcome = read(source, requestedTitle, requestedProvider, requestedDate, requestedCategory);
        } catch (Exception exception) {
            log.warn("OCR failed for medical report {}: {}", reportId, exception.getClass().getSimpleName());
            outcome = report -> fail(report, "OCR could not finish reading this document. Try a clear, well-lit image of one page.");
        }
        Consumer<MedicalReport> finish = outcome;
        // Reload the report: the patient may have deleted it while OCR was running.
        transactions.executeWithoutResult(status -> reports.findById(reportId)
                .filter(report -> PROCESSING.equals(report.getProcessingStatus()))
                .ifPresent(finish));
    }

    /** OCR work does not survive a restart, so reports left processing would otherwise poll forever. */
    @EventListener(ApplicationReadyEvent.class)
    public void failInterruptedReports() {
        try {
            transactions.executeWithoutResult(status -> reports.failUnfinished(
                    "OCR was interrupted. Delete this report and upload it again.",
                    DETECTING_PROVIDER, UNKNOWN_PROVIDER, Instant.now()));
        } catch (Exception exception) {
            log.warn("Could not check for interrupted medical reports: {}", exception.getClass().getSimpleName());
        }
    }

    private Consumer<MedicalReport> read(Source source, String requestedTitle, String requestedProvider,
            LocalDate requestedDate, String requestedCategory) {
        OcrProcessor.Result result = ocr.extract(source.filename(), source.contentType(), storage.download(source.objectPath()));
        String category = valueOr(requestedCategory, inferCategory(result.text()));
        MedicalDocumentValidator.ValidationResult validation = validator.validate(category, result.text());
        if (!validation.accepted()) return report -> fail(report, validation.message());
        String provider = valueOr(requestedProvider, inferProvider(result.text(), result.structuredData()));
        LocalDate date = requestedDate == null ? inferReportDate(result.text()) : requestedDate;
        String title = valueOr(requestedTitle, inferTitle(category, source.filename(), result.text()));
        String data = extractor.extract(category, result.text(), result.structuredData());
        return report -> report.complete(title, provider, date, category, result.text(), data);
    }

    private void fail(MedicalReport report, String message) {
        if (DETECTING_PROVIDER.equals(report.getProvider()))
            report.updateMetadata(report.getTitle(), UNKNOWN_PROVIDER, report.getReportDate(), report.getCategory());
        report.fail(message);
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

    private String inferProvider(String text, String structuredData) {
        // Prefer single cells: a row can merge the provider's column with unrelated text.
        List<String> candidates = new ArrayList<>(Objects.requireNonNullElse(extractor.cellTexts(structuredData), List.of()));
        candidates.addAll(List.of(Objects.requireNonNullElse(text, "").split("\\R")));
        for (String candidate : candidates) {
            String cleaned = candidate.replaceAll("\\s+", " ").trim();
            if (isProviderName(cleaned)) return cleaned.substring(0, Math.min(cleaned.length(), 200));
        }
        return UNKNOWN_PROVIDER;
    }

    private boolean isProviderName(String value) {
        return PROVIDER_NAME.matcher(value).find() && !NOT_PROVIDER_NAME.matcher(value).find()
                && value.trim().contains(" ");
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
        if ("Lab results".equals(category)) {
            for (String line : Objects.requireNonNullElse(text, "").split("\\R")) {
                Matcher panel = PANEL_TITLE.matcher(line.trim());
                if (panel.matches()) return titleCase(panel.group(1));
            }
        }
        String filename = originalName.replaceFirst("(?i)\\.(pdf|png|jpe?g)$", "")
                .replaceAll("[_-]+", " ").trim();
        return filename.isEmpty() ? category : filename.substring(0, Math.min(filename.length(), 200));
    }

    private String valueOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String titleCase(String value) {
        StringBuilder result = new StringBuilder();
        for (String word : value.toLowerCase(Locale.ROOT).split("\\s+")) {
            if (word.isEmpty()) continue;
            if (!result.isEmpty()) result.append(' ');
            result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return result.substring(0, Math.min(result.length(), 200));
    }

    private boolean containsAny(String text, String... values) {
        return Arrays.stream(values).anyMatch(text::contains);
    }
}
