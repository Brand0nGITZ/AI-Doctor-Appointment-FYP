package com.careLink.backend.ai;

public record TriageResult(
        String urgency,
        String symptomSummary,
        String suggestedAction,
        String specialist
) {
    static final String EMERGENCY = "EMERGENCY";
    static final String URGENT = "URGENT";
    static final String ROUTINE = "ROUTINE";

    static final String EMERGENCY_ACTION =
            "Call 999 or go to the nearest emergency department immediately.";
    static final String URGENT_ACTION =
            "See a doctor within 24 hours.";
    static final String ROUTINE_ACTION =
            "Book a routine clinic appointment within the next few days.";

    static TriageResult emergency(String summary) {
        return new TriageResult(EMERGENCY, summary, EMERGENCY_ACTION, "Emergency Department");
    }

    static TriageResult urgent(String summary) {
        return new TriageResult(URGENT, summary, URGENT_ACTION, "General Practitioner");
    }

    static TriageResult routine(String summary) {
        return new TriageResult(ROUTINE, summary, ROUTINE_ACTION, "General Practitioner");
    }
}
