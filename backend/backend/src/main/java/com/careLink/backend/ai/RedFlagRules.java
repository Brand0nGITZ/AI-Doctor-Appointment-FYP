package com.careLink.backend.ai;

import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class RedFlagRules {

    static final String EMERGENCY_MESSAGE =
            "Your message mentions possible emergency warning signs. "
            + "Please call 999 or go to the nearest emergency department right now. "
            + "Do not wait for this assessment to finish.";

    private static final List<List<String>> EMERGENCY_PATTERNS = List.of(
            List.of("chest pain", "chest pressure", "chest tightness", "crushing chest"),
            List.of("can't breathe", "cant breathe", "cannot breathe", "can not breathe",
                    "struggling to breathe", "struggling to breath", "gasping",
                    "is choking", "am choking", "i'm choking", "choking now"),
            List.of("coughing blood", "coughing up blood", "vomiting blood",
                    "severe bleeding", "bleeding heavily", "bleeding that won't stop",
                    "bleeding that wont stop"),
            List.of("face drooping", "face droop", "slurred speech", "can't speak clearly",
                    "cant speak clearly", "weakness on one side", "weak on one side",
                    "numb on one side", "numbness on one side", "drooping on one side",
                    "arm weakness", "sudden confusion", "worst headache of my life"),
            List.of("passed out", "unconscious", "collapsed", "fainted", "blackout"),
            List.of("seizure", "convulsion", "having a fit", "having fits"),
            List.of("suicide", "kill myself", "end my life", "self-harm", "self harm",
                    "hurt myself", "overdose"));

    public boolean matches(String messageText) {
        String normalized = normalize(messageText);
        if (normalized.isEmpty()) {
            return false;
        }
        return EMERGENCY_PATTERNS.stream()
                .flatMap(List::stream)
                .map(RedFlagRules::normalize)
                .anyMatch(pattern -> normalized.contains(pattern)
                        && !explicitlyNegated(normalized, pattern));
    }

    public String emergencyMessage() {
        return EMERGENCY_MESSAGE;
    }

    private static boolean explicitlyNegated(String text, String pattern) {
        return List.of(
                        "no ", "no current ", "without ", "denies ", "denied ",
                        "do not have ", "don't have ", "does not have ", "doesn't have ",
                        "did not have ", "didn't have ", "not having ",
                        "no plan to ", "no plans to ", "no intention to ", "no thoughts of ",
                        "no thought of ", "not thinking of ", "not going to ", "never ")
                .stream()
                .anyMatch(prefix -> text.contains(prefix + pattern));
    }

    private static String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT)
                .replace("’", "'")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
