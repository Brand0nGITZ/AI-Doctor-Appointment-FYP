package com.careLink.backend.ai;

import java.util.List;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

/**
 * Decides the urgency level from coded {@link TriageFacts}. Rules are checked in order
 * and the first match wins. Gemini's own urgency is only a cross-check: it can raise
 * the level for safety but can never lower what the rules decided.
 */
@Component
public class TriageDecisionTree {

    static final String RULE_SET_VERSION = "rules-v2";

    record Rule(String id, Predicate<TriageFacts> when, String urgency, String reason) {}

    public record Decision(String ruleId, String urgency, String reason, String aiUrgency) {}

    static final List<Rule> RULES = List.of(
            new Rule("R1", facts -> !facts.redFlags().isEmpty(), TriageResult.EMERGENCY,
                    "An emergency warning sign was reported."),
            new Rule("R2", TriageFacts::mentalHealthRisk, TriageResult.URGENT,
                    "Thoughts of death or self-harm were reported, which need a clinician's review within 24 hours."),
            new Rule("R3", facts -> "SEVERE".equals(facts.severity()), TriageResult.URGENT,
                    "The symptoms were described as severe."),
            new Rule("R4", facts -> "UNABLE".equals(facts.functionalImpact()), TriageResult.URGENT,
                    "The symptoms are stopping normal daily activities such as eating, drinking or walking."),
            new Rule("R5", facts -> "MODERATE".equals(facts.severity())
                    && "WORSENING".equals(facts.progression()), TriageResult.URGENT,
                    "Moderate symptoms that are getting worse."),
            new Rule("R6", facts -> "MODERATE".equals(facts.severity())
                    && !facts.riskFactors().isEmpty(), TriageResult.URGENT,
                    "Moderate symptoms in a patient with a higher-risk health factor."),
            new Rule("R7", facts -> facts.severity() == null, TriageResult.URGENT,
                    "How severe the symptoms are was not established, so the cautious level is used."),
            new Rule("R8", facts -> true, TriageResult.ROUTINE,
                    "No warning signs, and the symptoms are absent, mild, or moderate and not getting worse."));

    public Decision decide(TriageFacts facts, String aiUrgency) {
        Rule rule = RULES.stream().filter(candidate -> candidate.when().test(facts))
                .findFirst().orElseThrow();
        if (rank(aiUrgency) > rank(rule.urgency())) {
            return new Decision(rule.id() + "+AI", aiUrgency,
                    rule.reason() + " The assistant judged this more urgent, so the higher level is kept for safety.",
                    aiUrgency);
        }
        return new Decision(rule.id(), rule.urgency(), rule.reason(), aiUrgency);
    }

    private static int rank(String urgency) {
        if (TriageResult.EMERGENCY.equals(urgency)) return 2;
        if (TriageResult.URGENT.equals(urgency)) return 1;
        return 0;
    }
}
