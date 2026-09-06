package com.careLink.backend.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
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
    void streamsOnlyTextDeltasAndUsesGuidedInterviewContract() {
        String response = """
                event: interaction.created
                data: {"event_type":"interaction.created"}

                event: step.delta
                data: {"event_type":"step.delta","delta":{"type":"text","text":"When did "}}

                event: step.delta
                data: {"event_type":"step.delta","delta":{"type":"text","text":"it start?"}}

                event: done
                data: [DONE]

                """;

        server.expect(requestTo("https://gemini.test/interactions?alt=sse"))
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("\"stream\":true"),
                        org.hamcrest.Matchers.containsString("\"thinking_level\":\"minimal\""),
                        org.hamcrest.Matchers.containsString("\"max_output_tokens\":96"),
                        org.hamcrest.Matchers.containsString(
                                "Do not provide a final urgency result until all required fields are present"
                        ),
                        org.hamcrest.Matchers.containsString(
                                "If the latest reply does not clearly answer the previous question"
                        )
                )))
                .andRespond(withSuccess(response, MediaType.TEXT_EVENT_STREAM));

        List<String> chunks = new ArrayList<>();
        service.streamReply(
                new AiChatRequest("It hurts", List.of()),
                chunks::add
        );

        assertThat(chunks).containsExactly("When did ", "it start?");
        server.verify();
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
}
