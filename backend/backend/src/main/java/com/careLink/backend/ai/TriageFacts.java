package com.careLink.backend.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import tools.jackson.databind.JsonNode;

/**
 * Categorical facts Gemini reads from the conversation. The decision tree uses only
 * these coded values, never the patient's free text. Codes outside the fixed lists
 * are dropped.
 */
public record TriageFacts(
        String severity,
        String progression,
        String functionalImpact,
        List<String> redFlags,
        boolean mentalHealthRisk,
        List<String> riskFactors
) {
    static final List<String> SEVERITIES = List.of("NONE", "MILD", "MODERATE", "SEVERE");
    static final List<String> PROGRESSIONS = List.of("IMPROVING", "UNCHANGED", "WORSENING");
    static final List<String> FUNCTIONAL_IMPACTS = List.of("NORMAL", "LIMITED", "UNABLE");
    static final List<String> RED_FLAGS = List.of(
            "BREATHING_DIFFICULTY", "CHEST_PRESSURE", "STROKE_SIGNS", "UNCONSCIOUS",
            "SEIZURE", "SEVERE_BLEEDING", "ANAPHYLAXIS", "SELF_HARM_RISK");
    static final List<String> RISK_FACTORS = List.of(
            "PREGNANT", "INFANT_OR_TODDLER", "ELDERLY", "IMMUNOCOMPROMISED",
            "CHRONIC_HEART_LUNG_KIDNEY", "DIABETES");

    public TriageFacts {
        redFlags = redFlags == null ? List.of() : List.copyOf(redFlags);
        riskFactors = riskFactors == null ? List.of() : List.copyOf(riskFactors);
    }

    static TriageFacts empty() {
        return new TriageFacts(null, null, null, List.of(), false, List.of());
    }

    static TriageFacts parse(JsonNode node) {
        if (node == null || !node.isObject()) return empty();
        return new TriageFacts(
                code(node.path("severity"), SEVERITIES),
                code(node.path("progression"), PROGRESSIONS),
                code(node.path("functionalImpact"), FUNCTIONAL_IMPACTS),
                codes(node.path("redFlags"), RED_FLAGS),
                node.path("mentalHealthRisk").isBoolean() && node.path("mentalHealthRisk").asBoolean(),
                codes(node.path("riskFactors"), RISK_FACTORS));
    }

    /** Adds age-based risk from the patient profile, which is more reliable than the chat. */
    TriageFacts withPatientAge(Integer age) {
        if (age == null) return this;
        String ageRisk = age >= 65 ? "ELDERLY" : age < 3 ? "INFANT_OR_TODDLER" : null;
        if (ageRisk == null || riskFactors.contains(ageRisk)) return this;
        List<String> combined = new ArrayList<>(riskFactors);
        combined.add(ageRisk);
        return new TriageFacts(severity, progression, functionalImpact, redFlags, mentalHealthRisk,
                combined);
    }

    private static String code(JsonNode value, List<String> allowed) {
        if (!value.isTextual()) return null;
        String normalized = value.asText().trim().toUpperCase(Locale.ROOT);
        return allowed.contains(normalized) ? normalized : null;
    }

    private static List<String> codes(JsonNode values, List<String> allowed) {
        if (!values.isArray()) return List.of();
        List<String> result = new ArrayList<>();
        for (JsonNode value : values) {
            String normalized = code(value, allowed);
            if (normalized != null && !result.contains(normalized)) result.add(normalized);
        }
        return result;
    }
}
