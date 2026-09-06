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
                    "struggling to breathe", "struggling to breath", "gasping", "choking"),
            List.of("coughing blood", "coughing up blood", "vomiting blood",
                    "severe bleeding", "bleeding heavily", "bleeding that won't stop",
                    "bleeding that wont stop"),
            List.of("face drooping", "face droop", "slurred speech", "can't speak clearly",
                    "cant speak clearly", "one side", "sudden weakness on one side",
                    "arm weakness", "sudden confusion", "worst headache of my life"),
            List.of("passed out", "unconscious", "collapsed", "fainted", "blackout"),
            List.of("seizure", "convulsion", "fitting"),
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
                .anyMatch(normalized::contains);
    }

    public String emergencyMessage() {
        return EMERGENCY_MESSAGE;
    }

    private static String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT)
                .replace("’", "'")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
