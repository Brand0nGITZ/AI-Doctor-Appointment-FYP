package com.careLink.backend.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class AdaptiveTriageTurnTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void greetingIsInvalidAndDoesNotInventSymptomsOrCompleteTriage() {
        AdaptiveTriageTurn turn = parse("""
                {"reply":"Hello. Please tell me what symptoms you are experiencing today.",
                 "phase":"COLLECTING","inputQuality":"INVALID","symptoms":[],
                 "collectedFields":[],"missingFields":["symptoms"],"quickReplies":[],
                 "redFlagReported":false,"summary":null,"urgency":null,
                 "suggestedAction":null,"specialist":null,"rationale":null}
                """);

        assertThat(turn.inputQuality()).isEqualTo("INVALID");
        assertThat(turn.symptoms()).isEmpty();
        assertThat(turn.collectedFields()).isEmpty();
        assertThat(turn.interviewComplete()).isFalse();
    }

    @Test
    void invalidInputCannotCompleteEvenIfModelReturnsCompleteFields() {
        AdaptiveTriageTurn turn = parse("""
                {"reply":"Please describe your symptoms.","phase":"COMPLETE",
                 "inputQuality":"INVALID","symptoms":[],"collectedFields":[],
                 "missingFields":["symptoms"],"quickReplies":[],"redFlagReported":false,
                 "summary":"No symptoms supplied.","urgency":"ROUTINE",
                 "suggestedAction":"Book a routine appointment.",
                 "specialist":"General Practice","rationale":"None supplied."}
                """);

        assertThat(turn.interviewComplete()).isFalse();
        assertThatThrownBy(() -> turn.toResult(decide(turn)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void parsesFiveSymptomsWithNegationAndUncertainty() {
        AdaptiveTriageTurn turn = parse("""
                {"reply":"I understand. Which symptom is affecting you most right now?",
                 "phase":"COLLECTING","inputQuality":"VALID","symptoms":[
                   {"name":"fever","status":"PRESENT","primary":true,"duration":null,"severity":null,"progression":null,"details":null},
                   {"name":"cough","status":"PRESENT","primary":false,"duration":null,"severity":null,"progression":null,"details":null},
                   {"name":"headache","status":"PRESENT","primary":false,"duration":null,"severity":null,"progression":null,"details":null},
                   {"name":"chest pain","status":"DENIED","primary":false,"duration":null,"severity":null,"progression":null,"details":null},
                   {"name":"dizziness","status":"UNCERTAIN","primary":false,"duration":null,"severity":null,"progression":null,"details":null}],
                 "collectedFields":["five symptom statements"],"missingFields":["impact"],
                 "quickReplies":[],"redFlagReported":false,"summary":null,"urgency":null,
                 "suggestedAction":null,"specialist":null,"rationale":null}
                """);

        assertThat(turn.symptoms()).hasSize(5);
        assertThat(turn.symptoms()).extracting(AdaptiveTriageTurn.SymptomEvidence::status)
                .containsExactly("PRESENT", "PRESENT", "PRESENT", "DENIED", "UNCERTAIN");
    }

    @Test
    void confirmationIsNotPrematurelyFinalized() {
        AdaptiveTriageTurn turn = parse("""
                {"reply":"You have had a mild sore throat for two days without breathing trouble. Is that right?",
                 "phase":"CONFIRMING","inputQuality":"VALID","symptoms":[
                   {"name":"sore throat","status":"PRESENT","primary":true,"duration":"two days","severity":"mild","progression":"unchanged","details":null},
                   {"name":"breathing trouble","status":"DENIED","primary":false,"duration":null,"severity":null,"progression":null,"details":null}],
                 "collectedFields":["symptoms","duration","severity","safety screen"],
                 "missingFields":[],"quickReplies":["Yes, that's right","I need to correct something"],
                 "redFlagReported":false,"summary":"Mild sore throat for two days without breathing trouble.",
                 "urgency":null,"suggestedAction":null,"specialist":null,"rationale":null}
                """);

        assertThat(turn.interviewComplete()).isFalse();
        assertThat(turn.quickReplies()).containsExactly("Yes, that's right", "I need to correct something");
    }

    @Test
    void validatedCompleteTurnProducesTriageResult() {
        AdaptiveTriageTurn turn = parse("""
                {"reply":"Thanks. This should be reviewed urgently today.","phase":"COMPLETE",
                 "inputQuality":"CONFIRMATION","symptoms":[
                   {"name":"worsening fever","status":"PRESENT","primary":true,"duration":"three days","severity":"high","progression":"worsening","details":null}],
                 "collectedFields":["symptom","duration","severity","progression"],
                 "missingFields":[],"quickReplies":[],
                 "triageFacts":{"severity":"moderate","progression":"WORSENING",
                   "functionalImpact":"LIMITED","redFlags":[],"riskFactors":[]},
                 "summary":"High fever worsening over three days.","urgency":"URGENT",
                 "suggestedAction":"Arrange a same-day clinical assessment.",
                 "specialist":"Emergency Department","rationale":"Worsening high fever needs timely assessment."}
                """);

        TriageDecisionTree.Decision decision = decide(turn);
        assertThat(decision.ruleId()).isEqualTo("R5");
        TriageResult result = turn.toResult(decision);
        assertThat(result.urgency()).isEqualTo(TriageResult.URGENT);
        assertThat(result.suggestedAction()).isEqualTo("Arrange a same-day clinical assessment.");
        assertThat(result.specialist()).isEqualTo("General Practice");
    }

    @Test
    void rulesOverrideTheModelsLowerUrgencyAndItsMismatchedAdvice() {
        AdaptiveTriageTurn turn = parse("""
                {"reply":"Thanks for confirming.","phase":"COMPLETE","inputQuality":"CONFIRMATION",
                 "triageFacts":{"severity":"SEVERE","progression":"UNCHANGED",
                   "functionalImpact":"LIMITED","redFlags":[],"riskFactors":[]},
                 "summary":"Severe back pain for one day.","urgency":"ROUTINE",
                 "suggestedAction":"Book a routine appointment.","specialist":"Orthopaedics",
                 "rationale":"Back pain without warning signs."}
                """);

        TriageResult result = turn.toResult(decide(turn));
        assertThat(result.urgency()).isEqualTo(TriageResult.URGENT);
        assertThat(result.suggestedAction()).isEqualTo(TriageResult.URGENT_ACTION);
        assertThat(result.specialist()).isEqualTo("Orthopaedics");
    }

    @Test
    void codedWarningSignEndsTheInterviewAsEmergency() {
        AdaptiveTriageTurn turn = parse("""
                {"reply":"How long have you felt this way?","phase":"COLLECTING","inputQuality":"VALID",
                 "triageFacts":{"severity":null,"progression":null,"functionalImpact":null,
                   "redFlags":["ANAPHYLAXIS","not-a-code"],"riskFactors":[]},
                 "summary":null,"urgency":null}
                """);

        assertThat(turn.facts().redFlags()).containsExactly("ANAPHYLAXIS");
        assertThat(turn.phase()).isEqualTo(AdaptiveTriageTurn.EMERGENCY);
        assertThat(turn.reply()).contains("999");
        assertThat(turn.isComplete()).isTrue();
        TriageResult result = turn.toResult(decide(turn));
        assertThat(result.urgency()).isEqualTo(TriageResult.EMERGENCY);
        assertThat(result.specialist()).isEqualTo("Emergency Department");
    }

    @Test
    void mentalHealthRiskMustBeAJsonBooleanTrue() {
        AdaptiveTriageTurn coded = parse("""
                {"reply":"Thank you for telling me.","phase":"COLLECTING",
                 "triageFacts":{"mentalHealthRisk":true}}
                """);
        AdaptiveTriageTurn text = parse("""
                {"reply":"Thank you for telling me.","phase":"COLLECTING",
                 "triageFacts":{"mentalHealthRisk":"maybe"}}
                """);
        AdaptiveTriageTurn missing = parse("""
                {"reply":"Thank you for telling me.","phase":"COLLECTING","triageFacts":{}}
                """);

        assertThat(coded.facts().mentalHealthRisk()).isTrue();
        assertThat(coded.phase()).isEqualTo(AdaptiveTriageTurn.COLLECTING);
        assertThat(text.facts().mentalHealthRisk()).isFalse();
        assertThat(missing.facts().mentalHealthRisk()).isFalse();
    }

    private TriageDecisionTree.Decision decide(AdaptiveTriageTurn turn) {
        return new TriageDecisionTree().decide(turn.facts(), turn.aiUrgency());
    }

    @Test
    void rejectsUnstructuredModelOutput() {
        assertThatThrownBy(() -> AdaptiveTriageTurn.parse(mapper, "How long have you had it?"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void toleratesCodeFencesAroundJson() {
        AdaptiveTriageTurn turn = parse("""
                ```json
                {"reply":"How long have you had the rash?","phase":"COLLECTING"}
                ```
                """);

        assertThat(turn.reply()).isEqualTo("How long have you had the rash?");
        assertThat(turn.phase()).isEqualTo(AdaptiveTriageTurn.COLLECTING);
    }

    private AdaptiveTriageTurn parse(String json) {
        return AdaptiveTriageTurn.parse(mapper, json);
    }
}
