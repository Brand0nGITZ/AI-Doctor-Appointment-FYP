package com.careLink.backend.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiServiceTests {

    private MockRestServiceServer server;
    private GeminiService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://gemini.test");
        server = MockRestServiceServer.bindTo(builder).build();
        service = new GeminiService(builder.build(), "gemini-test", JsonMapper.builder().build());
    }

    @Test
    void includesPreviousTurnsInConversationOrder() {
        AiChatRequest request = new AiChatRequest(
                "Since yesterday",
                List.of(
                        new AiChatMessage("assistant", "What is the main symptom?"),
                        new AiChatMessage("user", "Headache"),
                        new AiChatMessage("assistant", "When did it start?")
                )
        );

        assertThat(service.buildConversationInput(request)).isEqualTo("""
                Conversation so far:
                assistant: What is the main symptom?
                user: Headache
                assistant: When did it start?
                user: Since yesterday""");
    }

    @Test
    void createsAnAdaptiveStructuredTurnInsteadOfUsingTheFixedQuestionOrder() {
        String modelJson = """
                {"reply":"It sounds like fever is bothering you more, and you also have a cough. Have you measured your temperature?","phase":"COLLECTING","inputQuality":"VALID","symptoms":[{"name":"fever","status":"PRESENT","primary":true,"duration":null,"severity":"worse than cough","progression":null,"details":null},{"name":"cough","status":"PRESENT","primary":false,"duration":null,"severity":null,"progression":null,"details":null}],"collectedFields":["fever","cough","chief concern"],"missingFields":["measured temperature"],"quickReplies":["Yes","No","Not sure"],"triageFacts":{"severity":null,"progression":null,"functionalImpact":null,"redFlags":[],"riskFactors":[]},"summary":null,"urgency":null,"suggestedAction":null,"specialist":null,"rationale":null}
                """.trim();
        String response = """
                {"steps":[{"type":"model_output","content":[{"type":"text","text":%s}]}]}
                """.formatted(jsonString(modelJson));

        server.expect(requestTo("https://gemini.test/interactions"))
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("\"max_output_tokens\":1600"),
                        org.hamcrest.Matchers.containsString("\"thinking_level\":\"minimal\""),
                        org.hamcrest.Matchers.containsString(
                                "\"response_format\":{\"type\":\"text\",\"mime_type\":\"application/json\"}"),
                        org.hamcrest.Matchers.containsString("Never force a fixed questionnaire order"),
                        org.hamcrest.Matchers.containsString("Greetings such as"),
                        org.hamcrest.Matchers.containsString("Do not label URGENT cases as EMERGENCY"),
                        org.hamcrest.Matchers.containsString(
                                "Never name or suggest a disease, condition or likely cause"),
                        org.hamcrest.Matchers.containsString(
                                "CareLink's clinical rules decide the final urgency from triageFacts"),
                        org.hamcrest.Matchers.containsString("fever is worse than cough"),
                        org.hamcrest.Matchers.containsString("user: I think fever is worst than cough")
                )))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));

        AdaptiveTriageTurn turn = service.conductTriageTurn(new AiChatRequest(
                "I think fever is worst than cough",
                List.of(new AiChatMessage("assistant", "What symptoms are you experiencing today?"))));

        assertThat(turn.phase()).isEqualTo(AdaptiveTriageTurn.COLLECTING);
        assertThat(turn.symptoms()).extracting(AdaptiveTriageTurn.SymptomEvidence::name)
                .containsExactly("fever", "cough");
        assertThat(turn.symptoms().getFirst().primary()).isTrue();
        assertThat(turn.reply()).contains("fever is bothering you more");
        assertThat(turn.quickReplies()).containsExactly("Yes", "No", "Not sure");
        server.verify();
    }

    @Test
    void fallsBackToFlashLiteWhenPrimaryModelIsTemporarilyUnavailable() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://fallback.test");
        server = MockRestServiceServer.bindTo(builder).build();
        service = new GeminiService(builder.build(), "gemini-primary",
                "gemini-3.5-flash-lite", JsonMapper.builder().build());

        server.expect(requestTo("https://fallback.test/interactions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "\"model\":\"gemini-primary\"")))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators
                        .withStatus(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));

        String modelJson = """
                {"reply":"Please describe the symptoms you are experiencing.","phase":"COLLECTING","inputQuality":"INVALID","symptoms":[],"collectedFields":[],"missingFields":["symptoms"],"quickReplies":[],"triageFacts":{"severity":null,"progression":null,"functionalImpact":null,"redFlags":[],"riskFactors":[]},"summary":null,"urgency":null,"suggestedAction":null,"specialist":null,"rationale":null}
                """.trim();
        String response = """
                {"steps":[{"type":"model_output","content":[{"type":"text","text":%s}]}]}
                """.formatted(jsonString(modelJson));
        server.expect(requestTo("https://fallback.test/interactions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "\"model\":\"gemini-3.5-flash-lite\"")))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));

        AdaptiveTriageTurn turn = service.conductTriageTurn(
                new AiChatRequest("hi", List.of(new AiChatMessage("assistant", "Describe your symptoms."))));

        assertThat(turn.inputQuality()).isEqualTo("INVALID");
        assertThat(service.modelName()).isEqualTo("gemini-3.5-flash-lite");
        server.verify();
    }

    @Test
    void asksTheFallbackModelOnceWhenAReplyBreaksTheFormatOrGeminiHasAServerError() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://retry.test");
        server = MockRestServiceServer.bindTo(builder).build();
        service = new GeminiService(builder.build(), "gemini-primary", "gemini-backup", JsonMapper.builder().build());
        String broken = """
                {"steps":[{"type":"model_output","content":[{"type":"text","text":"{\\"reply\\": \\"Have you"}]}]}
                """;
        String good = """
                {"steps":[{"type":"model_output","content":[{"type":"text","text":%s}]}]}
                """.formatted(jsonString("""
                {"reply":"Have you had any fever?","phase":"COLLECTING","inputQuality":"VALID","symptoms":[],"collectedFields":[],"missingFields":[],"quickReplies":[],"triageFacts":{"severity":null,"progression":null,"functionalImpact":null,"redFlags":[],"riskFactors":[]},"summary":null,"urgency":null,"suggestedAction":null,"specialist":null,"rationale":null}
                """.trim()));
        var serverError = org.springframework.test.web.client.response.MockRestResponseCreators
                .withStatus(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR);
        AiChatRequest request = new AiChatRequest("Neither", List.of(new AiChatMessage("assistant", "Any fever?")));

        // Turn 1: a cut-off reply, then a good one from the fallback model. Turn 2: a server error, then a good one.
        server.expect(requestTo("https://retry.test/interactions"))
                .andRespond(withSuccess(broken, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://retry.test/interactions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"model\":\"gemini-backup\"")))
                .andRespond(withSuccess(good, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://retry.test/interactions")).andRespond(serverError);
        server.expect(requestTo("https://retry.test/interactions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"model\":\"gemini-backup\"")))
                .andRespond(withSuccess(good, MediaType.APPLICATION_JSON));
        // Turn 3: an answer in a shape that cannot be read at all, then a good one.
        server.expect(requestTo("https://retry.test/interactions"))
                .andRespond(withSuccess("{\"steps\":\"not a list\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://retry.test/interactions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"model\":\"gemini-backup\"")))
                .andRespond(withSuccess(good, MediaType.APPLICATION_JSON));

        assertThat(service.conductTriageTurn(request).reply()).isEqualTo("Have you had any fever?");
        assertThat(service.conductTriageTurn(request).reply()).isEqualTo("Have you had any fever?");
        assertThat(service.conductTriageTurn(request).reply()).isEqualTo("Have you had any fever?");
        server.verify();
    }

    @Test
    void aRequestGeminiRefusesIsNotAskedAgain() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://refused.test");
        server = MockRestServiceServer.bindTo(builder).build();
        service = new GeminiService(builder.build(), "gemini-primary", "gemini-backup", JsonMapper.builder().build());
        server.expect(org.springframework.test.web.client.ExpectedCount.once(), requestTo("https://refused.test/interactions"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators
                        .withStatus(org.springframework.http.HttpStatus.BAD_REQUEST));

        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.web.client.RestClientResponseException.class,
                () -> service.conductTriageTurn(new AiChatRequest("hi", List.of())));
        server.verify();
    }

    private String jsonString(String value) {
        return JsonMapper.builder().build().writeValueAsString(value);
    }
}
