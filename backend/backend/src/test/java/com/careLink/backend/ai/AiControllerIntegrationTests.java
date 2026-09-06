package com.careLink.backend.ai;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "google.ai.api-key=test-key")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiControllerIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void streamingChatRequiresFirebaseTokenInsteadOfReturningGenericForbidden() throws Exception {
        mockMvc.perform(post("/api/ai/chat/stream")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .content("{\"message\":\"Headache\",\"history\":[]}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("A Firebase ID token is required."));
    }
}
