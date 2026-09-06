package com.careLink.backend.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class GuidedTriageInterviewTest {
    private final GuidedTriageInterview interview = new GuidedTriageInterview();

    @Test
    void asksForDurationImmediatelyAfterTheMainSymptom() {
        var turn = interview.respond(new AiChatRequest(
                "back pain",
                List.of(new AiChatMessage("assistant", TriageSessionService.INITIAL_PROMPT))));

        assertThat(turn.reply()).isEqualTo("How long have you had this symptom?");
        assertThat(turn.extraction().mainSymptom()).isEqualTo("back pain");
        assertThat(turn.extraction().missingFields()).contains("duration");
    }

    @Test
    void completesASevereAssessmentFromValidatedAnswers() {
        var turn = interview.respond(new AiChatRequest(
                "No regular medicines",
                List.of(
                        assistant(TriageSessionService.INITIAL_PROMPT), user("back pain"),
                        assistant(GuidedTriageInterview.DURATION_QUESTION), user("five days"),
                        assistant(GuidedTriageInterview.SEVERITY_QUESTION), user("10"),
                        assistant(GuidedTriageInterview.PROGRESSION_QUESTION), user("worse"),
                        assistant(GuidedTriageInterview.RED_FLAG_QUESTION), user("no"),
                        assistant(GuidedTriageInterview.MEDICAL_CONTEXT_QUESTION))));

        assertThat(turn.extraction().isComplete()).isTrue();
        assertThat(turn.extraction().severity()).isEqualTo("SEVERE");
        assertThat(turn.extraction().progression()).isEqualTo("WORSENING");
        assertThat(turn.reply()).contains("enough information");
    }

    @Test
    void reasksProgressionWhenTheAnswerIsNotOneOfTheExpectedChoices() {
        var turn = interview.respond(new AiChatRequest(
                "No",
                List.of(
                        assistant(TriageSessionService.INITIAL_PROMPT), user("back pain"),
                        assistant(GuidedTriageInterview.DURATION_QUESTION), user("five days"),
                        assistant(GuidedTriageInterview.SEVERITY_QUESTION), user("6"),
                        assistant(GuidedTriageInterview.PROGRESSION_QUESTION))));

        assertThat(turn.reply()).isEqualTo(GuidedTriageInterview.PROGRESSION_QUESTION);
        assertThat(turn.extraction().progression()).isNull();
    }

    private AiChatMessage assistant(String text) {
        return new AiChatMessage("assistant", text);
    }

    private AiChatMessage user(String text) {
        return new AiChatMessage("user", text);
    }
}
