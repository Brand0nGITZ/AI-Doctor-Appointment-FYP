package com.careLink.backend.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class MedicalDocumentValidator {
    private static final Pattern DATE = Pattern.compile("\\b(?:\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}|\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Pattern CLINICAL_VALUE = Pattern.compile("\\b\\d+(?:\\.\\d+)?\\s*(?:mg|g|ml|mmol|mol|iu|bpm|mmhg|cm|mm|%)\\b");
    private static final List<String> ISSUER_TERMS = List.of(
            "clinic", "klinik", "hospital", "medical centre", "medical center", "laboratory", "lab ",
            "radiology", "pharmacy", "doctor", "dr.");
    private static final Map<String, List<List<String>>> CATEGORY_SIGNALS = Map.of(
            "Lab results", List.of(
                    List.of("laboratory", "lab result", "blood test", "pathology"),
                    List.of("result", "reference range", "normal range"),
                    List.of("haemoglobin", "hemoglobin", "platelet", "glucose", "cholesterol", "creatinine")),
            "Imaging", List.of(
                    List.of("radiology", "imaging report", "x-ray", "xray", "ultrasound", "mri", "ct scan"),
                    List.of("findings", "observation"),
                    List.of("impression", "conclusion")),
            "Prescriptions", List.of(
                    List.of("prescription", "rx", "medication"),
                    List.of("dosage", "dose", "tablet", "capsule", "syrup"),
                    List.of("daily", "twice", "frequency", "after food", "before food")),
            "Medical certificate", List.of(
                    List.of("medical certificate", "sick certificate", "certificate of illness"),
                    List.of("patient", "name of patient"),
                    List.of("unfit", "medical leave", "sick leave", "rest from"),
                    List.of("doctor", "dr.", "medical practitioner")),
            "Other", List.of(
                    List.of("patient", "diagnosis", "clinical", "treatment", "medical"),
                    List.of("doctor", "clinic", "hospital", "provider")));

    public ValidationResult validate(String category, String extractedText) {
        String normalized = extractedText == null ? "" : extractedText.toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ").trim();
        if (normalized.replaceAll("[^a-z0-9]", "").length() < 40) {
            return ValidationResult.rejected("The file does not contain enough readable text to validate as a medical document.");
        }

        boolean hasDate = DATE.matcher(normalized).find();
        boolean hasIssuer = containsAny(normalized, ISSUER_TERMS);
        List<List<String>> groups = CATEGORY_SIGNALS.get(category);
        if (groups == null) return ValidationResult.rejected("Choose a supported medical document category.");

        int matchedGroups = (int) groups.stream().filter(group -> containsAny(normalized, group)).count();
        if ("Lab results".equals(category) && CLINICAL_VALUE.matcher(normalized).find()) matchedGroups++;
        int requiredGroups = "Medical certificate".equals(category) ? 3 : 2;

        if (!hasDate || !hasIssuer || matchedGroups < requiredGroups) {
            return ValidationResult.rejected("The OCR text does not match the selected category. Use a demo document with a date, clinic or provider, and the expected medical sections.");
        }
        return new ValidationResult(true, "Structurally accepted for this proof of concept. This is not real-world credential verification.");
    }

    private boolean containsAny(String text, List<String> terms) {
        return terms.stream().anyMatch(text::contains);
    }

    public record ValidationResult(boolean accepted, String message) {
        static ValidationResult rejected(String message) { return new ValidationResult(false, message); }
    }
}
