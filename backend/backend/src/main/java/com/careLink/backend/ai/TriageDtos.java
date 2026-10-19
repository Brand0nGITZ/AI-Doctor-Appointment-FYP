package com.careLink.backend.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

final class TriageDtos {
    private TriageDtos() {}

    record StartResponse(Long sessionId, String status, Instant createdAt, String initialPrompt) {}

    record MessageRequest(
            @NotBlank(message = "Message is required")
            @Size(max = 4000, message = "Message must not exceed 4000 characters")
            String messageText
    ) {}

    record SessionSummaryResponse(
            Long sessionId,
            String status,
            Instant startedAt,
            Instant completedAt,
            String urgencyLevel,
            String symptomSummary,
            String suggestedAction,
            String preview
    ) {}

    record SessionMessageResponse(String senderType, String text, int sequenceNumber, Instant createdAt) {}

    record SessionDetailResponse(
            Long sessionId,
            String status,
            Instant startedAt,
            Instant completedAt,
            String urgencyLevel,
            String symptomSummary,
            String suggestedAction,
            String specialist,
            String rationale,
            List<AdaptiveTriageTurn.SymptomEvidence> symptoms,
            List<SessionMessageResponse> messages
    ) {}

    record SummaryResponse(
            Long sessionId,
            String status,
            String urgency,
            String suggestedAction,
            String symptomSummary,
            boolean isDiagnosis,
            String safetyNotice
    ) {}

    record AssessmentProgressResponse(
            List<String> collectedFields,
            List<String> missingFields,
            boolean interviewComplete,
            String phase,
            List<String> quickReplies
    ) {}

    record TriageResultEvent(
            Long sessionId,
            String urgency,
            String symptomSummary,
            String suggestedAction,
            String specialist,
            String rationale,
            List<AdaptiveTriageTurn.SymptomEvidence> symptoms,
            boolean isDiagnosis
    ) {
        static TriageResultEvent from(Long sessionId, TriageResult result) {
            return from(sessionId, result, null, List.of());
        }

        static TriageResultEvent from(Long sessionId, TriageResult result, String rationale,
                List<AdaptiveTriageTurn.SymptomEvidence> symptoms) {
            return new TriageResultEvent(sessionId, result.urgency(), result.symptomSummary(),
                    result.suggestedAction(), result.specialist(), rationale, symptoms, false);
        }
    }
}
