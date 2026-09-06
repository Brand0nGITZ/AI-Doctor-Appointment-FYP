package com.careLink.backend.ai;

import com.careLink.backend.auth.AuthService;
import com.careLink.backend.auth.FirebaseTokenVerifier;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/triage/chats")
public class TriageController {
    private final TriageSessionService sessions;
    private final TriageDecisionTree decisionTree;
    private final GuidedTriageInterview guidedInterview;
    private final RedFlagRules redFlagRules;
    private final FirebaseTokenVerifier tokenVerifier;
    private final Executor aiExecutor;

    public TriageController(TriageSessionService sessions,
                            TriageDecisionTree decisionTree, GuidedTriageInterview guidedInterview,
                            RedFlagRules redFlagRules,
                            FirebaseTokenVerifier tokenVerifier,
                            @Qualifier("aiExecutor") Executor aiExecutor) {
        this.sessions = sessions;
        this.decisionTree = decisionTree;
        this.guidedInterview = guidedInterview;
        this.redFlagRules = redFlagRules;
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

        if (redFlagRules.matches(request.messageText())) {
            streamEmergencyOverride(emitter, sessionId, identity.uid(), request.messageText());
        } else {
            streamGuidedInterview(emitter, sessionId, identity.uid(), request.messageText());
        }
        return emitter;
    }

    private void streamEmergencyOverride(SseEmitter emitter, Long sessionId, String firebaseUid,
            String messageText) {
        aiExecutor.execute(() -> {
            try {
                sessions.addPatientMessage(sessionId, firebaseUid, messageText);
                String emergencyReply = redFlagRules.emergencyMessage();
                send(emitter, "token", new AiStreamChunk(emergencyReply));
                sessions.addAssistantMessage(sessionId, firebaseUid, emergencyReply);
                TriageResult result = TriageResult.emergency(
                        "Emergency warning signs reported by the patient.");
                sessions.finalizeSession(sessionId, firebaseUid, result);
                send(emitter, "meta", new TriageDtos.AssessmentProgressResponse(
                        java.util.List.of("red flags"), java.util.List.of(), true));
                send(emitter, "result", TriageDtos.TriageResultEvent.from(sessionId, result));
                send(emitter, "done", new AiStreamChunk(""));
                emitter.complete();
            } catch (RuntimeException | LinkageError error) {
                completeWithError(emitter, error);
            }
        });
    }

    private void streamGuidedInterview(SseEmitter emitter, Long sessionId, String firebaseUid,
            String messageText) {
        aiExecutor.execute(() -> {
            try {
                AiChatRequest aiRequest = sessions.addPatientMessage(sessionId, firebaseUid, messageText);
                GuidedTriageInterview.Turn turn = guidedInterview.respond(aiRequest);
                send(emitter, "token", new AiStreamChunk(turn.reply()));
                sessions.addAssistantMessage(sessionId, firebaseUid, turn.reply());
                TriageExtraction extraction = turn.extraction();
                send(emitter, "meta", new TriageDtos.AssessmentProgressResponse(
                        extraction.collectedFields(), extraction.missingFields(),
                        extraction.isComplete()));
                if (extraction.isComplete()) {
                    TriageResult result = decisionTree.classify(extraction);
                    sessions.finalizeSession(sessionId, firebaseUid, result);
                    send(emitter, "result", TriageDtos.TriageResultEvent.from(sessionId, result));
                }
                send(emitter, "done", new AiStreamChunk(""));
                emitter.complete();
            } catch (RuntimeException | LinkageError error) {
                completeWithError(emitter, error);
            }
        });
    }

    private void completeWithError(SseEmitter emitter, Throwable error) {
        try {
            send(emitter, "error", new AiStreamChunk("The AI response could not be completed."));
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
