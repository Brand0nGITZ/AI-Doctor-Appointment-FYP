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

    static final String EMERGENCY_MESSAGE =
            "Your answers include emergency warning signs. "
            + "Please call 999 or go to the nearest emergency department right now. "
            + "Do not wait for this assessment to finish.";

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

    static TriageResult aiAssessed(String urgency, String summary, String suggestedAction,
            String specialist) {
        String normalizedUrgency = URGENT.equals(urgency) ? URGENT : ROUTINE;
        String safeDefaultAction = URGENT.equals(normalizedUrgency) ? URGENT_ACTION : ROUTINE_ACTION;
        String action = suggestedAction == null || suggestedAction.isBlank()
                ? safeDefaultAction
                : suggestedAction.trim();
        // The emergency department is reserved for EMERGENCY results.
        String recommendedSpecialist = specialist == null || specialist.isBlank()
                || "Emergency Department".equals(specialist)
                ? "General Practice"
                : specialist.trim();
        return new TriageResult(normalizedUrgency, summary.trim(), action, recommendedSpecialist);
    }
}
