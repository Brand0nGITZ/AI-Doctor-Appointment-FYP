package com.careLink.backend.ai;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * One validated Gemini turn. The reply is patient-facing while the other fields
 * form the machine-readable state used by the backend, UI, and clinic handoff.
 */
public record AdaptiveTriageTurn(
        String reply,
        String phase,
        String inputQuality,
        List<SymptomEvidence> symptoms,
        List<String> collectedFields,
        List<String> missingFields,
        List<String> quickReplies,
        TriageFacts facts,
        String summary,
        String urgency,
        String suggestedAction,
        String specialist,
        String rationale
) {
    static final String COLLECTING = "COLLECTING";
    static final String CONFIRMING = "CONFIRMING";
    static final String COMPLETE = "COMPLETE";
    static final String EMERGENCY = "EMERGENCY";

    private static final Set<String> PHASES = Set.of(COLLECTING, CONFIRMING, COMPLETE, EMERGENCY);
    private static final Set<String> INPUT_QUALITIES = Set.of(
            "VALID", "INVALID", "AMBIGUOUS", "CONFIRMATION", "CORRECTION");
    private static final Set<String> URGENCIES = Set.of(
            TriageResult.ROUTINE, TriageResult.URGENT, TriageResult.EMERGENCY);
    private static final Set<String> SPECIALTIES = Set.of(
            "General Practice", "Paediatrics", "Women's Health", "Dermatology",
            "Cardiology", "ENT", "Orthopaedics", "Mental Health",
            "Chronic Disease Management", "Vaccination", "Emergency Department");

    public AdaptiveTriageTurn {
        symptoms = symptoms == null ? List.of() : List.copyOf(symptoms);
        facts = facts == null ? TriageFacts.empty() : facts;
        collectedFields = cleanList(collectedFields, 12);
        missingFields = cleanList(missingFields, 12);
        quickReplies = cleanList(quickReplies, 4);
    }

    static AdaptiveTriageTurn parse(JsonMapper mapper, String rawReply) {
        JsonNode root = jsonObject(mapper, rawReply);
        if (root == null || !root.isObject()) {
            throw new IllegalStateException("Gemini returned an invalid structured triage turn");
        }

        String reply = requiredText(root, "reply");
        String phase = enumValue(root, "phase", PHASES, COLLECTING);
        TriageFacts facts = TriageFacts.parse(root.path("triageFacts"));
        if (!facts.redFlags().isEmpty() && !EMERGENCY.equals(phase)) {
            // A coded warning sign ends the interview even if the model kept asking questions.
            phase = EMERGENCY;
            reply = TriageResult.EMERGENCY_MESSAGE;
        }
        String inputQuality = enumValue(root, "inputQuality", INPUT_QUALITIES, "AMBIGUOUS");
        String urgency = enumValue(root, "urgency", URGENCIES, null);
        List<SymptomEvidence> symptoms = parseSymptoms(root.path("symptoms"));

        return new AdaptiveTriageTurn(
                reply,
                phase,
                inputQuality,
                symptoms,
                stringList(root.path("collectedFields"), 12),
                stringList(root.path("missingFields"), 12),
                stringList(root.path("quickReplies"), 4),
                facts,
                optionalText(root, "summary"),
                urgency,
                optionalText(root, "suggestedAction"),
                normalizedSpecialist(optionalText(root, "specialist")),
                optionalText(root, "rationale"));
    }

    /** Emergency ends the interview immediately; otherwise the patient must confirm a summary. */
    boolean isComplete() {
        if (EMERGENCY.equals(phase)) return true;
        boolean usableInput = !"INVALID".equals(inputQuality) && !"AMBIGUOUS".equals(inputQuality);
        return usableInput && COMPLETE.equals(phase) && summary != null && !summary.isBlank();
    }

    /** Gemini's own urgency estimate, used only as a cross-check by the decision tree. */
    String aiUrgency() {
        return EMERGENCY.equals(phase) ? TriageResult.EMERGENCY : urgency;
    }

    TriageResult toResult(TriageDecisionTree.Decision decision) {
        if (!isComplete()) {
            throw new IllegalStateException("Gemini attempted to finish without a complete triage result");
        }
        if (TriageResult.EMERGENCY.equals(decision.urgency())) {
            return TriageResult.emergency(summary == null || summary.isBlank()
                    ? "Emergency warning signs reported by the patient."
                    : summary);
        }
        // Gemini's wording only fits when it reached the same level as the rules.
        String action = decision.urgency().equals(urgency) ? suggestedAction : null;
        return TriageResult.aiAssessed(decision.urgency(), summary, action, specialist);
    }

    boolean interviewComplete() {
        return isComplete();
    }

    /** Reads the symptom profile back from a persisted assessment snapshot. */
    static List<SymptomEvidence> symptomsFromSnapshot(JsonMapper mapper, String snapshot) {
        if (snapshot == null || snapshot.isBlank()) return List.of();
        try {
            return parseSymptoms(mapper.readTree(snapshot).path("symptoms"));
        } catch (RuntimeException invalidSnapshot) {
            return List.of();
        }
    }

    /** Reads the outermost JSON object, tolerating code fences or stray text around it. */
    private static JsonNode jsonObject(JsonMapper mapper, String rawReply) {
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

    private static List<SymptomEvidence> parseSymptoms(JsonNode node) {
        if (!node.isArray()) return List.of();
        List<SymptomEvidence> values = new ArrayList<>();
        for (JsonNode item : node) {
            if (values.size() >= 12 || !item.isObject()) break;
            String name = optionalText(item, "name");
            if (name == null) continue;
            String status = enumValue(item, "status", Set.of("PRESENT", "DENIED", "UNCERTAIN"),
                    "UNCERTAIN");
            values.add(new SymptomEvidence(
                    name,
                    status,
                    item.path("primary").asBoolean(false),
                    optionalText(item, "duration"),
                    optionalText(item, "severity"),
                    optionalText(item, "progression"),
                    optionalText(item, "details")));
        }
        return List.copyOf(values);
    }

    private static List<String> stringList(JsonNode node, int limit) {
        if (!node.isArray()) return List.of();
        List<String> values = new ArrayList<>();
        for (JsonNode item : node) {
            if (values.size() >= limit) break;
            String value = item.isTextual() ? item.asText().trim() : "";
            if (!value.isBlank()) values.add(value);
        }
        return cleanList(values, limit);
    }

    private static List<String> cleanList(List<String> values, int limit) {
        if (values == null || values.isEmpty()) return List.of();
        LinkedHashSet<String> cleaned = new LinkedHashSet<>();
        for (String value : values) {
            if (cleaned.size() >= limit) break;
            if (value != null && !value.isBlank()) cleaned.add(value.trim());
        }
        return List.copyOf(cleaned);
    }

    private static String requiredText(JsonNode root, String field) {
        String value = optionalText(root, field);
        if (value == null) {
            throw new IllegalStateException("Gemini triage response is missing " + field);
        }
        return value;
    }

    private static String optionalText(JsonNode root, String field) {
        JsonNode value = root.path(field);
        if (!value.isTextual()) return null;
        String text = value.asText().trim();
        return text.isBlank() ? null : text;
    }

    private static String enumValue(JsonNode root, String field, Set<String> allowed,
            String fallback) {
        String value = optionalText(root, field);
        if (value == null) return fallback;
        String normalized = value.toUpperCase(Locale.ROOT);
        return allowed.contains(normalized) ? normalized : fallback;
    }

    private static String normalizedSpecialist(String specialist) {
        if (specialist == null || !SPECIALTIES.contains(specialist)) {
            return "General Practice";
        }
        return specialist;
    }

    public record SymptomEvidence(
            String name,
            String status,
            boolean primary,
            String duration,
            String severity,
            String progression,
            String details
    ) {}
}
