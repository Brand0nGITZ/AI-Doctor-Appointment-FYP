package com.careLink.backend.ai;

import com.careLink.backend.auth.AuthService;
import com.careLink.backend.auth.FirebaseTokenVerifier;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/triage/chats")
public class TriageController {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(TriageController.class);
    private final TriageSessionService sessions;
    private final GeminiService geminiService;
    private final TriageDecisionTree decisionTree;
    private final FirebaseTokenVerifier tokenVerifier;
    private final Executor aiExecutor;

    public TriageController(TriageSessionService sessions,
                            GeminiService geminiService,
                            TriageDecisionTree decisionTree,
                            FirebaseTokenVerifier tokenVerifier,
                            @Qualifier("aiExecutor") Executor aiExecutor) {
        this.sessions = sessions;
        this.geminiService = geminiService;
        this.decisionTree = decisionTree;
        this.tokenVerifier = tokenVerifier;
        this.aiExecutor = aiExecutor;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TriageDtos.StartResponse start(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        var identity = tokenVerifier.verify(AuthService.bearer(authorization));
        return sessions.start(identity.uid());
    }

    @GetMapping
    java.util.List<TriageDtos.SessionSummaryResponse> list(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        var identity = tokenVerifier.verify(AuthService.bearer(authorization));
        return sessions.listSessions(identity.uid());
    }

    @GetMapping("/{sessionId}")
    TriageDtos.SessionDetailResponse detail(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long sessionId) {
        var identity = tokenVerifier.verify(AuthService.bearer(authorization));
        return sessions.sessionDetail(sessionId, identity.uid());
    }

    @GetMapping("/{sessionId}/summary")
    TriageDtos.SummaryResponse summary(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long sessionId) {
        var identity = tokenVerifier.verify(AuthService.bearer(authorization));
        return sessions.summary(sessionId, identity.uid());
    }

    @PostMapping(value = "/{sessionId}/messages/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter streamMessage(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long sessionId,
            @Valid @RequestBody TriageDtos.MessageRequest request) {
        var identity = tokenVerifier.verify(AuthService.bearer(authorization));
        SseEmitter emitter = new SseEmitter(90_000L);

        streamAdaptiveInterview(emitter, sessionId, identity.uid(), request.messageText());
        return emitter;
    }

    private void streamAdaptiveInterview(SseEmitter emitter, Long sessionId, String firebaseUid,
            String messageText) {
        aiExecutor.execute(() -> {
            try {
                AiChatRequest aiRequest = sessions.addPatientMessage(sessionId, firebaseUid, messageText);
                AdaptiveTriageTurn turn = geminiService.conductTriageTurn(aiRequest);
                send(emitter, "token", new AiStreamChunk(turn.reply()));
                send(emitter, "meta", new TriageDtos.AssessmentProgressResponse(
                        turn.collectedFields(), turn.missingFields(), turn.interviewComplete(),
                        turn.phase(), turn.quickReplies()));
                sessions.addAssistantMessage(sessionId, firebaseUid, turn.reply());
                if (turn.isComplete()) {
                    var context = aiRequest.patientContext();
                    TriageDecisionTree.Decision decision = decisionTree.decide(
                            turn.facts().withPatientAge(context == null ? null : context.age()),
                            turn.aiUrgency());
                    TriageResult result = turn.toResult(decision);
                    String rationale = turn.rationale() == null
                            ? decision.reason()
                            : decision.reason() + "\n\n" + turn.rationale();
                    sessions.finalizeSession(sessionId, firebaseUid, result,
                            geminiService.assessmentSnapshot(turn, decision), rationale,
                            geminiService.modelName(), GeminiService.ADAPTIVE_PROMPT_VERSION
                                    + "/" + TriageDecisionTree.RULE_SET_VERSION);
                    send(emitter, "result", TriageDtos.TriageResultEvent.from(sessionId, result,
                            rationale, turn.symptoms()));
                }
                send(emitter, "done", new AiStreamChunk(""));
                emitter.complete();
            } catch (RuntimeException | LinkageError error) {
                completeWithError(emitter, error);
            }
        });
    }

    private void completeWithError(SseEmitter emitter, Throwable error) {
        // The kind only: the message of a non-Gemini failure could hold the patient's words.
        log.warn("Triage turn failed: {}", error.getClass().getSimpleName());
        try {
            // Without the AI there is no warning-sign check, so always point to emergency care.
            String message = "The AI response could not be completed. Please try again.";
            if (error instanceof RestClientResponseException response
                    && (response.getStatusCode().value() == 429
                    || response.getStatusCode().value() == 503)) {
                message = "The triage service is temporarily busy. Your conversation is saved; please try again shortly.";
            }
            send(emitter, "error", new AiStreamChunk(message
                    + " If your symptoms are severe, call 999 or go to the nearest emergency department."));
            emitter.complete();
        } catch (RuntimeException ignored) {
            emitter.completeWithError(error);
        }
    }

    private void send(SseEmitter emitter, String eventName, Object payload) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(payload));
        } catch (IOException error) {
            throw new IllegalStateException("AI stream disconnected", error);
        }
    }
}
