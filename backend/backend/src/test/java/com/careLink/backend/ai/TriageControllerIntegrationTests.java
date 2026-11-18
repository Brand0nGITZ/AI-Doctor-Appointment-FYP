package com.careLink.backend.ai;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.careLink.backend.auth.FirebaseIdentity;
import com.careLink.backend.auth.FirebaseTokenVerifier;
import com.careLink.backend.security.VerifiedFirebaseToken;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "google.ai.api-key=test-key")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TriageControllerIntegrationTests {
    @Autowired MockMvc mockMvc;
    @MockitoBean FirebaseTokenVerifier tokenVerifier;
    @MockitoBean com.careLink.backend.security.FirebaseTokenVerifier securityTokenVerifier;
    @MockitoBean TriageSessionService sessions;

    @Test
    void startsAuthenticatedTriageSession() throws Exception {
        when(tokenVerifier.verify("firebase-token"))
                .thenReturn(new FirebaseIdentity("patient-uid", "patient@example.com"));
        when(securityTokenVerifier.verify("firebase-token"))
                .thenReturn(new VerifiedFirebaseToken("patient-uid", "patient@example.com", false, true));
        when(sessions.start("patient-uid")).thenReturn(new TriageDtos.StartResponse(
                73L, "ACTIVE", Instant.parse("2026-09-06T10:00:00Z"),
                TriageSessionService.INITIAL_PROMPT));

        mockMvc.perform(post("/api/v1/triage/chats")
                        .header("Authorization", "Bearer firebase-token"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sessionId").value(73))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void startRequiresFirebaseToken() throws Exception {
        mockMvc.perform(post("/api/v1/triage/chats"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("A Firebase ID token is required."));
    }

    @Test
    void listsSessionsForAuthenticatedPatient() throws Exception {
        authorizePatient();

        when(sessions.listSessions("patient-uid")).thenReturn(java.util.List.of(
                new TriageDtos.SessionSummaryResponse(73L, "COMPLETED",
                        Instant.parse("2026-09-06T10:00:00Z"),
                        Instant.parse("2026-09-06T10:05:00Z"),
                        "URGENT", "Headache for 2 days.", "See a doctor within 24 hours.",
                        "Headache")));

        mockMvc.perform(get("/api/v1/triage/chats")
                        .header("Authorization", "Bearer firebase-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sessionId").value(73))
                .andExpect(jsonPath("$[0].urgencyLevel").value("URGENT"))
                .andExpect(jsonPath("$[0].preview").value("Headache"));
    }

    @Test
    void returnsSessionDetailWithMessages() throws Exception {
        authorizePatient();

        when(sessions.sessionDetail(73L, "patient-uid")).thenReturn(
                new TriageDtos.SessionDetailResponse(73L, "ACTIVE",
                        Instant.parse("2026-09-06T10:00:00Z"), null,
                        null, null, null, null, null, java.util.List.of(),
                        java.util.List.of(new TriageDtos.SessionMessageResponse(
                                "ASSISTANT", TriageSessionService.INITIAL_PROMPT, 1,
                                Instant.parse("2026-09-06T10:00:00Z")))));

        mockMvc.perform(get("/api/v1/triage/chats/73")
                        .header("Authorization", "Bearer firebase-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value(73))
                .andExpect(jsonPath("$.messages[0].senderType").value("ASSISTANT"));
    }

    @Test
    void returnsFinalSummaryForCompletedSession() throws Exception {
        authorizePatient();

        when(sessions.summary(73L, "patient-uid")).thenReturn(new TriageDtos.SummaryResponse(
                73L, "COMPLETED", "ROUTINE",
                "Book a routine clinic appointment within the next few days.",
                "Sore throat for 1 day.", false, TriageSessionService.SAFETY_NOTICE));

        mockMvc.perform(get("/api/v1/triage/chats/73/summary")
                        .header("Authorization", "Bearer firebase-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.urgency").value("ROUTINE"))
                .andExpect(jsonPath("$.isDiagnosis").value(false));
    }

    private void authorizePatient() {
        when(tokenVerifier.verify("firebase-token"))
                .thenReturn(new FirebaseIdentity("patient-uid", "patient@example.com"));
        when(securityTokenVerifier.verify("firebase-token"))
                .thenReturn(new VerifiedFirebaseToken("patient-uid", "patient@example.com", false, true));
    }
}
