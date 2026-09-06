package com.careLink.backend.ai;

import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class GuidedTriageInterview {
    static final String DURATION_QUESTION = "How long have you had this symptom?";
    static final String SEVERITY_QUESTION = "How severe is it on a scale from 0 to 10?";
    static final String PROGRESSION_QUESTION = "Is it getting better, worse, or staying the same?";
    static final String RED_FLAG_QUESTION =
            "Do you have severe weakness, numbness, breathing trouble, fainting, or uncontrolled bleeding?";
    static final String MEDICAL_CONTEXT_QUESTION =
            "Do you have medical conditions, pregnancy, recent surgery, or regular medicines?";
    static final String COMPLETE_MESSAGE =
            "Thank you. I have enough information to assess the urgency.";

    private static final Pattern SCORE = Pattern.compile("(?<!\\d)(10|[0-9])(?!\\d)");

    public Turn respond(AiChatRequest request) {
        MutableAnswers answers = new MutableAnswers();
        String previousAssistant = TriageSessionService.INITIAL_PROMPT;

        for (AiChatMessage message : request.history()) {
            if ("assistant".equalsIgnoreCase(message.role())) {
                previousAssistant = message.text();
            } else if ("user".equalsIgnoreCase(message.role())) {
                capture(previousAssistant, message.text(), answers);
            }
        }
        capture(previousAssistant, request.message(), answers);

        TriageExtraction extraction = answers.toExtraction();
        return new Turn(nextQuestion(extraction), extraction);
    }

    private void capture(String question, String answer, MutableAnswers answers) {
        if (answer == null || answer.isBlank()) return;
        String prompt = question == null ? "" : question.toLowerCase(Locale.ROOT);
        String value = answer.trim();

        if (asksForSeverity(prompt)) {
            answers.severity = severity(value);
        } else if (asksForProgression(prompt)) {
            answers.progression = progression(value);
        } else if (asksForRedFlags(prompt)) {
            Boolean reported = yesNo(value);
            if (reported != null) {
                answers.redFlagScreened = true;
                answers.redFlagReported = reported;
            }
        } else if (asksForMedicalContext(prompt)) {
            answers.medicalContext = normalizeNone(value);
        } else if (asksForDuration(prompt)) {
            answers.duration = value;
        } else if (answers.mainSymptom == null) {
            answers.mainSymptom = value;
        }
    }

    private String nextQuestion(TriageExtraction extraction) {
        if (extraction.mainSymptom() == null) return TriageSessionService.INITIAL_PROMPT;
        if (extraction.duration() == null) return DURATION_QUESTION;
        if (extraction.severity() == null) return SEVERITY_QUESTION;
        if (extraction.progression() == null) return PROGRESSION_QUESTION;
        if (!extraction.redFlagScreened()) return RED_FLAG_QUESTION;
        if (extraction.medicalContext() == null) return MEDICAL_CONTEXT_QUESTION;
        return COMPLETE_MESSAGE;
    }

    private boolean asksForDuration(String prompt) {
        return prompt.contains("how long") || prompt.contains("duration") || prompt.contains("when did");
    }

    private boolean asksForSeverity(String prompt) {
        return prompt.contains("scale from") || prompt.contains("scale of") || prompt.contains("how severe");
    }

    private boolean asksForProgression(String prompt) {
        return prompt.contains("getting better") || prompt.contains("getting worse")
                || prompt.contains("staying the same") || prompt.contains("changed since");
    }

    private boolean asksForRedFlags(String prompt) {
        return prompt.contains("severe weakness") || prompt.contains("warning sign")
                || prompt.contains("breathing trouble") || prompt.contains("uncontrolled bleeding");
    }

    private boolean asksForMedicalContext(String prompt) {
        return prompt.contains("medical condition") || prompt.contains("regular medicine")
                || prompt.contains("recent surgery") || prompt.contains("pregnan");
    }

    private String severity(String answer) {
        String normalized = answer.toLowerCase(Locale.ROOT);
        var score = SCORE.matcher(normalized);
        if (score.find()) {
            int value = Integer.parseInt(score.group());
            if (value <= 3) return "MILD";
            if (value <= 6) return "MODERATE";
            return "SEVERE";
        }
        if (normalized.contains("mild")) return "MILD";
        if (normalized.contains("moderate")) return "MODERATE";
        if (normalized.contains("severe")) return "SEVERE";
        return null;
    }

    private String progression(String answer) {
        String normalized = answer.toLowerCase(Locale.ROOT);
        if (normalized.contains("wors")) return "WORSENING";
        if (normalized.contains("better") || normalized.contains("improv")) return "IMPROVING";
        if (normalized.contains("same") || normalized.contains("unchanged")
                || normalized.contains("stable")) return "UNCHANGED";
        return null;
    }

    private Boolean yesNo(String answer) {
        String normalized = answer.trim().toLowerCase(Locale.ROOT);
        if (normalized.matches("^(yes|y|yeah|yep|i do)([.!])?$")) return true;
        if (normalized.matches("^(no|n|nope|none|not sure)([.!])?$")) return false;
        return null;
    }

    private String normalizeNone(String answer) {
        Boolean no = yesNo(answer);
        return Boolean.FALSE.equals(no) ? "None reported" : answer;
    }

    public record Turn(String reply, TriageExtraction extraction) {}

    private static final class MutableAnswers {
        private String mainSymptom;
        private String duration;
        private String severity;
        private String progression;
        private boolean redFlagScreened;
        private boolean redFlagReported;
        private String medicalContext;

        private TriageExtraction toExtraction() {
            boolean complete = mainSymptom != null && duration != null && severity != null
                    && progression != null && redFlagScreened && medicalContext != null;
            return new TriageExtraction(mainSymptom, duration, severity, progression,
                    redFlagScreened, redFlagReported, medicalContext, complete);
        }
    }
}
