package com.careLink.backend.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import java.util.List;

public record AiChatRequest(
        @NotBlank(message = "Message is required")
        @Size(max = 4000, message = "Message must not exceed 4000 characters")
        String message,
        @Size(max = 20, message = "History must not exceed 20 messages")
        List<@Valid AiChatMessage> history,
        PatientContext patientContext
) {
    public AiChatRequest(String message, List<AiChatMessage> history) {
        this(message, history, null);
    }

    public AiChatRequest {
        history = history == null ? List.of() : List.copyOf(history);
    }

    public record PatientContext(Integer age, String gender, String knownAllergies) {}
}
