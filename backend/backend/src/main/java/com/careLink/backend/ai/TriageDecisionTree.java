package com.careLink.backend.ai;

import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class TriageDecisionTree {

    private static final List<String> HIGH_RISK_CONTEXT_KEYWORDS = List.of(
            "diabet", "pregnan", "heart", "cardiac", "hypertension", "high blood pressure",
            "cancer", "chemo", "immunocompromised", "hiv", "dialysis", "kidney failure",
            "copd", "emphysema", "stroke", "recent surgery", "post-surgery", "anticoagulant",
            "blood thinner", "elderly", "baby", "infant", "toddler", "newborn");

    public TriageResult classify(TriageExtraction extraction) {
        String summary = summarize(extraction);
        if (extraction.redFlagReported()) {
            return TriageResult.emergency(summary);
        }
        if ("SEVERE".equals(extraction.severity())) {
            return TriageResult.urgent(summary);
        }
        if ("MODERATE".equals(extraction.severity())) {
            if ("WORSENING".equals(extraction.progression()) || highRiskContext(extraction)) {
                return TriageResult.urgent(summary);
            }
            return TriageResult.routine(summary);
        }
        return TriageResult.routine(summary);
    }

    String summarize(TriageExtraction extraction) {
        StringBuilder summary = new StringBuilder();
        if (extraction.mainSymptom() != null) {
            summary.append(capitalize(extraction.mainSymptom()));
        }
        if (extraction.duration() != null) {
            summary.append(summary.isEmpty() ? "" : " for ").append(extraction.duration());
        }
        if (extraction.severity() != null) {
            summary.append(", ").append(extraction.severity().toLowerCase(Locale.ROOT))
                    .append(" severity");
        }
        if ("WORSENING".equals(extraction.progression())) {
            summary.append(" and worsening");
        } else if ("IMPROVING".equals(extraction.progression())) {
            summary.append(" and improving");
        }
        if (summary.isEmpty()) {
            summary.append("Symptom assessment");
        }
        return summary.append(".").toString();
    }

    private boolean highRiskContext(TriageExtraction extraction) {
        String context = extraction.medicalContext() == null
                ? ""
                : extraction.medicalContext().toLowerCase(Locale.ROOT);
        return HIGH_RISK_CONTEXT_KEYWORDS.stream().anyMatch(context::contains);
    }

    private String capitalize(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return trimmed;
        return Character.toUpperCase(trimmed.charAt(0)) + trimmed.substring(1);
    }
}
