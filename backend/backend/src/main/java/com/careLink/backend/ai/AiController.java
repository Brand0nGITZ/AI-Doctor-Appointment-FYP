package com.careLink.backend.ai;

import com.careLink.backend.auth.AuthService;
import com.careLink.backend.auth.FirebaseTokenVerifier;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final GeminiService geminiService;
    private final FirebaseTokenVerifier tokenVerifier;
    private final Executor aiExecutor;

    public AiController(
            GeminiService geminiService,
            FirebaseTokenVerifier tokenVerifier,
            @Qualifier("aiExecutor") Executor aiExecutor
    ) {
        this.geminiService = geminiService;
        this.tokenVerifier = tokenVerifier;
        this.aiExecutor = aiExecutor;
    }

    @PostMapping("/chat")
    public AiChatResponse chat(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody AiChatRequest request
    ) {
        verifyFirebaseUser(authorization);
        return new AiChatResponse(geminiService.generateReply(request));
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamChat(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody AiChatRequest request
    ) {
        verifyFirebaseUser(authorization);
        SseEmitter emitter = new SseEmitter(90_000L);

        aiExecutor.execute(() -> {
            try {
                geminiService.streamReply(request, text -> send(emitter, "token", new AiStreamChunk(text)));
                send(emitter, "done", new AiStreamChunk(""));
                emitter.complete();
            } catch (Exception error) {
                try {
                    send(emitter, "error", new AiStreamChunk("The AI response could not be completed."));
                    emitter.complete();
                } catch (RuntimeException ignored) {
                    emitter.completeWithError(error);
                }
            }
        });

        return emitter;
    }

    private void verifyFirebaseUser(String authorization) {
        tokenVerifier.verify(AuthService.bearer(authorization));
    }

    private void send(SseEmitter emitter, String eventName, AiStreamChunk chunk) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(chunk));
        } catch (IOException error) {
            throw new IllegalStateException("AI stream disconnected", error);
        }
    }
}
