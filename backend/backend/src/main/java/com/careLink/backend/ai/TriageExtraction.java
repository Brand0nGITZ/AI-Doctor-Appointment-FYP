package com.careLink.backend.ai;

import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public record TriageExtraction(
        String mainSymptom,
        String duration,
        String severity,
        String progression,
        boolean redFlagScreened,
        boolean redFlagReported,
        String medicalContext,
        boolean interviewComplete
) {
    static final List<String> FIELD_LABELS = List.of(
            "symptom", "duration", "severity", "progression", "red flags", "medical context");

    static TriageExtraction empty() {
        return new TriageExtraction(null, null, null, null, false, false, null, false);
    }

    static JsonNode parseTree(JsonMapper mapper, String rawReply) {
        if (rawReply == null || rawReply.isBlank()) {
            return null;
        }
        String json = rawReply.replace("```json", "").replace("```", "").trim();
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        try {
            return mapper.readTree(json.substring(start, end + 1));
        } catch (RuntimeException error) {
            return null;
        }
    }

    static TriageExtraction parse(JsonNode root) {
        if (root == null || !root.isObject()) {
            return empty();
        }
        return new TriageExtraction(
                text(root, "mainSymptom"),
                text(root, "duration"),
                severity(root),
                progression(root),
                root.path("redFlagScreened").asBoolean(false),
                root.path("redFlagReported").asBoolean(false),
                text(root, "medicalContext"),
                root.path("interviewComplete").asBoolean(false));
    }

    List<String> missingFields() {
        List<String> missing = new ArrayList<>();
        if (isBlank(mainSymptom)) missing.add(FIELD_LABELS.get(0));
        if (isBlank(duration)) missing.add(FIELD_LABELS.get(1));
        if (isBlank(severity)) missing.add(FIELD_LABELS.get(2));
        if (isBlank(progression)) missing.add(FIELD_LABELS.get(3));
        if (!redFlagScreened) missing.add(FIELD_LABELS.get(4));
        if (isBlank(medicalContext)) missing.add(FIELD_LABELS.get(5));
        return missing;
    }

    List<String> collectedFields() {
        List<String> missing = missingFields();
        return FIELD_LABELS.stream().filter(field -> !missing.contains(field)).toList();
    }

    boolean isComplete() {
        return isBlank(mainSymptom) || isBlank(duration) || isBlank(severity)
                || isBlank(progression) || isBlank(medicalContext)
                ? false
                : redFlagScreened;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        String textValue = value.asText();
        return textValue == null || textValue.isBlank() ? null : textValue.trim();
    }

    private static String severity(JsonNode node) {
        String value = text(node, "severity");
        if (value == null) return null;
        return switch (value.toUpperCase()) {
            case "MILD", "LOW" -> "MILD";
            case "MODERATE", "MEDIUM" -> "MODERATE";
            case "SEVERE", "HIGH", "EXTREME" -> "SEVERE";
            default -> null;
        };
    }

    private static String progression(JsonNode node) {
        String value = text(node, "progression");
        if (value == null) return null;
        return switch (value.toUpperCase()) {
            case "IMPROVING", "BETTER", "IMPROVED" -> "IMPROVING";
            case "UNCHANGED", "SAME", "STABLE" -> "UNCHANGED";
            case "WORSENING", "WORSE", "WORSENS" -> "WORSENING";
            default -> null;
        };
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
