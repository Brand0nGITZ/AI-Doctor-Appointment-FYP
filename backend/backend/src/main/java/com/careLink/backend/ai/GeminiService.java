package com.careLink.backend.ai;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
public class GeminiService {

    private static final String SYSTEM_INSTRUCTION = """
            You are CareLink, an educational medical-triage interview assistant.
            Conduct a guided interview instead of asking the patient for everything at once.

            At every turn:
            1. Check the full conversation for immediate red flags such as severe breathing
               difficulty, chest pressure, stroke signs, unconsciousness, severe bleeding,
               seizure, or thoughts of self-harm. If present, stop interviewing and clearly
               advise immediate emergency care or local emergency services.
            2. Otherwise, collect these required fields in order: main symptom, exact duration,
               severity, progression, one symptom-specific red-flag screen, and relevant medical
               context. Vital signs are optional when the patient does not know them.
            3. Do not provide a final urgency result until all required fields are present.
               Never infer a missing field. In particular, onset such as "suddenly" is not a
               duration.
            4. Ask exactly one short question for exactly one missing data point. Do not use
               "and" or "or" to combine questions, and do not present a list of questions.
            5. If the latest reply does not clearly answer the previous question, briefly
               acknowledge that and rephrase the same single question. Do not classify yet.
            6. Once every required field is present, do not ask another question. Respond in
               exactly three short lines: "Urgency: ...", "Summary: ...", and "Next step: ...".
               Use only Emergency, Urgent, or Routine. Do not diagnose.

            Keep interview questions under 20 words and final results under 45 words. Use plain
            text without Markdown headings,
            asterisks, or tables. Do not provide medication or treatment instructions.
            The application already displays an educational-use warning, so do not repeat it.
            """;

    private static final String EXTRACTION_INSTRUCTION = """
            You extract structured symptom-interview data from a patient conversation.
            Read the whole conversation and return ONLY one JSON object with exactly these keys:
            mainSymptom (string or null), duration (string or null),
            severity ("MILD", "MODERATE" or "SEVERE", or null),
            progression ("IMPROVING", "UNCHANGED" or "WORSENING", or null),
            redFlagScreened (boolean, true when the assistant asked about emergency warning
            signs and the patient clearly answered),
            redFlagReported (boolean, true when the patient described an emergency warning sign),
            medicalContext (string or null), interviewComplete (boolean).
            Use null when the patient has not clearly answered that item yet. Never guess or
            infer a missing value. Return raw JSON only, without code fences or extra text.
            """;

    private final RestClient client;
    private final String model;
    private final JsonMapper jsonMapper;

    public GeminiService(
            RestClient geminiRestClient,
            @Value("${google.ai.model}") String model,
            JsonMapper jsonMapper
    ) {
        this.client = geminiRestClient;
        this.model = model;
        this.jsonMapper = jsonMapper;
    }

    public TriageExtraction extractTriageFields(AiChatRequest chatRequest) {
        InteractionRequest request = new InteractionRequest(
                model,
                buildHistoryInput(chatRequest.history()).toString(),
                EXTRACTION_INSTRUCTION,
                new GenerationConfig("minimal", 180),
                false,
                false
        );

        InteractionResponse interaction = client.post()
                .uri("/interactions")
                .body(request)
                .retrieve()
                .body(InteractionResponse.class);

        StringBuilder replyBuilder = new StringBuilder();
        if (interaction != null && interaction.steps() != null) {
            for (InteractionStep step : interaction.steps()) {
                if ("model_output".equals(step.type()) && step.content() != null) {
                    for (InteractionContent content : step.content()) {
                        if ("text".equals(content.type()) && content.text() != null) {
                            replyBuilder.append(content.text());
                        }
                    }
                }
            }
        }
        return TriageExtraction.parse(TriageExtraction.parseTree(jsonMapper, replyBuilder.toString()));
    }

    public String generateReply(AiChatRequest chatRequest) {
        InteractionRequest request = interactionRequest(chatRequest, false);

        InteractionResponse interaction = client.post()
                .uri("/interactions")
                .body(request)
                .retrieve()
                .body(InteractionResponse.class);

        StringBuilder replyBuilder = new StringBuilder();

        if (interaction != null && interaction.steps() != null) {
            for (InteractionStep step : interaction.steps()) {
                if ("model_output".equals(step.type()) && step.content() != null) {
                    for (InteractionContent content : step.content()) {
                        if ("text".equals(content.type()) && content.text() != null) {
                            replyBuilder.append(content.text());
                        }
                    }
                }
            }
        }

        String reply = replyBuilder.toString();
        if (reply.isBlank()) {
            throw new IllegalStateException("Gemini returned an empty response");
        }

        return reply;
    }

    public void streamReply(AiChatRequest chatRequest, Consumer<String> onText) {
        InteractionRequest request = interactionRequest(chatRequest, true);

        client.post()
                .uri("/interactions?alt=sse")
                .body(request)
                .exchange((httpRequest, response) -> {
                    if (response.getStatusCode().isError()) {
                        throw new IllegalStateException(
                                "Gemini streaming request failed with HTTP " + response.getStatusCode().value()
                        );
                    }

                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                            response.getBody(),
                            StandardCharsets.UTF_8
                    ))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (line.startsWith("data:")) {
                                emitTextDelta(line.substring(5).trim(), onText);
                            }
                        }
                    } catch (IOException error) {
                        throw new IllegalStateException("Could not read Gemini stream", error);
                    }
                    return null;
                });
    }

    private InteractionRequest interactionRequest(AiChatRequest request, boolean stream) {
        return new InteractionRequest(
                model,
                buildConversationInput(request),
                SYSTEM_INSTRUCTION,
                new GenerationConfig("minimal", 96),
                false,
                stream
        );
    }

    String buildConversationInput(AiChatRequest request) {
        StringBuilder input = buildHistoryInput(request.history());
        input.append("user: ").append(request.message().trim());
        return input.toString();
    }

    private StringBuilder buildHistoryInput(List<AiChatMessage> history) {
        StringBuilder input = new StringBuilder("Conversation so far:\n");
        for (AiChatMessage message : history) {
            input.append(message.role()).append(": ").append(message.text().trim()).append('\n');
        }
        return input;
    }

    private void emitTextDelta(String data, Consumer<String> onText) {
        if (data.isBlank() || "[DONE]".equals(data)) {
            return;
        }

        JsonNode event = jsonMapper.readTree(data);
        JsonNode delta = event.path("delta");
        if ("step.delta".equals(event.path("event_type").asText())
                && "text".equals(delta.path("type").asText())) {
            String text = delta.path("text").asText();
            if (!text.isEmpty()) {
                onText.accept(text);
            }
        }
    }

    private record InteractionRequest(
            String model,
            String input,
            String system_instruction,
            GenerationConfig generation_config,
            boolean store,
            boolean stream
    ) {
    }

    private record GenerationConfig(String thinking_level, int max_output_tokens) {
    }

    private record InteractionResponse(List<InteractionStep> steps) {
    }

    private record InteractionStep(String type, List<InteractionContent> content) {
    }

    private record InteractionContent(String type, String text) {
    }
}
