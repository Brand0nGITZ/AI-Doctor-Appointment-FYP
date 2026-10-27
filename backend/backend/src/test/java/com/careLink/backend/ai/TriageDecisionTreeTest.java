package com.careLink.backend.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class TriageDecisionTreeTest {
    private final TriageDecisionTree tree = new TriageDecisionTree();

    @Test
    void r1WarningSignIsEmergency() {
        var decision = tree.decide(facts("MILD", "UNCHANGED", "NORMAL",
                List.of("BREATHING_DIFFICULTY"), false, List.of()), null);
        assertEquals("R1", decision.ruleId());
        assertEquals(TriageResult.EMERGENCY, decision.urgency());
    }

    @Test
    void r1ImmediateSelfHarmRiskStaysEmergencyEvenWithMentalHealthRisk() {
        var decision = tree.decide(facts("MODERATE", "UNCHANGED", "LIMITED",
                List.of("SELF_HARM_RISK"), true, List.of()), null);
        assertEquals("R1", decision.ruleId());
        assertEquals(TriageResult.EMERGENCY, decision.urgency());
    }

    @Test
    void r2ThoughtsOfDeathWithoutPlanAreUrgentEvenWhenOtherwiseMild() {
        var decision = tree.decide(facts("MILD", "UNCHANGED", "NORMAL", List.of(), true, List.of()), null);
        assertEquals("R2", decision.ruleId());
        assertEquals(TriageResult.URGENT, decision.urgency());
    }

    @Test
    void r3SevereIsUrgent() {
        var decision = tree.decide(facts("SEVERE", "UNCHANGED", "LIMITED", List.of(), false, List.of()), null);
        assertEquals("R3", decision.ruleId());
        assertEquals(TriageResult.URGENT, decision.urgency());
    }

    @Test
    void r4UnableToFunctionIsUrgent() {
        var decision = tree.decide(facts("MILD", "UNCHANGED", "UNABLE", List.of(), false, List.of()), null);
        assertEquals("R4", decision.ruleId());
        assertEquals(TriageResult.URGENT, decision.urgency());
    }

    @Test
    void r5ModerateAndWorseningIsUrgent() {
        var decision = tree.decide(facts("MODERATE", "WORSENING", "LIMITED", List.of(), false, List.of()), null);
        assertEquals("R5", decision.ruleId());
        assertEquals(TriageResult.URGENT, decision.urgency());
    }

    @Test
    void r6ModerateWithRiskFactorIsUrgent() {
        var decision = tree.decide(facts("MODERATE", "UNCHANGED", "LIMITED",
                List.of(), false, List.of("DIABETES")), null);
        assertEquals("R6", decision.ruleId());
        assertEquals(TriageResult.URGENT, decision.urgency());
    }

    @Test
    void r7UnknownSeverityIsTreatedCautiously() {
        var decision = tree.decide(facts(null, "UNCHANGED", "NORMAL", List.of(), false, List.of()), null);
        assertEquals("R7", decision.ruleId());
        assertEquals(TriageResult.URGENT, decision.urgency());
    }

    @Test
    void r8MildOrStableModerateIsRoutine() {
        assertEquals(TriageResult.ROUTINE, tree.decide(
                facts("MILD", "WORSENING", "NORMAL", List.of(), false, List.of("DIABETES")), null).urgency());
        assertEquals("R8", tree.decide(
                facts("NONE", null, "NORMAL", List.of(), false, List.of("INFANT_OR_TODDLER")), null).ruleId());
        var decision = tree.decide(facts("MODERATE", "UNCHANGED", "LIMITED", List.of(), false, List.of()), null);
        assertEquals("R8", decision.ruleId());
        assertEquals(TriageResult.ROUTINE, decision.urgency());
    }

    @Test
    void aiCanRaiseButNeverLowerTheRuleResult() {
        var raised = tree.decide(facts("MILD", "UNCHANGED", "NORMAL", List.of(), false, List.of()),
                TriageResult.URGENT);
        assertEquals("R8+AI", raised.ruleId());
        assertEquals(TriageResult.URGENT, raised.urgency());

        var kept = tree.decide(facts("SEVERE", "WORSENING", "UNABLE", List.of(), false, List.of()),
                TriageResult.ROUTINE);
        assertEquals("R3", kept.ruleId());
        assertEquals(TriageResult.URGENT, kept.urgency());
    }

    @Test
    void profileAgeAddsRiskFactor() {
        var elderly = facts("MODERATE", "UNCHANGED", "LIMITED", List.of(), false, List.of()).withPatientAge(70);
        assertEquals("R6", tree.decide(elderly, null).ruleId());
        var adult = facts("MODERATE", "UNCHANGED", "LIMITED", List.of(), false, List.of()).withPatientAge(30);
        assertEquals("R8", tree.decide(adult, null).ruleId());
    }

    private TriageFacts facts(String severity, String progression, String impact,
            List<String> redFlags, boolean mentalHealthRisk, List<String> riskFactors) {
        return new TriageFacts(severity, progression, impact, redFlags, mentalHealthRisk, riskFactors);
    }
}
