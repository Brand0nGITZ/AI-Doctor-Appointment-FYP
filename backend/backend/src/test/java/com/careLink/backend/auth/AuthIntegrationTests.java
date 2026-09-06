package com.careLink.backend.auth;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"debug=false", "logging.level.root=WARN"})
@ActiveProfiles("test")
class AuthIntegrationTests {
    @Autowired WebApplicationContext context;
    @MockitoBean SupabaseGateway gateway;
    @MockitoBean FirebaseTokenVerifier tokenVerifier;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(tokenVerifier.verify("firebase-token"))
                .thenReturn(new FirebaseIdentity("firebase-uid", "patient@example.com"));
    }

    @Test
    void profileRequiresFirebaseBearerToken() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        verifyNoInteractions(gateway);
    }

    @Test
    void patientRegistrationUsesVerifiedFirebaseIdentity() throws Exception {
        when(gateway.request(eq(HttpMethod.POST), eq("/rest/v1/rpc/register_firebase_patient"), anyMap()))
                .thenReturn(profile());
        mvc.perform(post("/api/v1/auth/register")
                .header("Authorization", "Bearer firebase-token")
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"fullName":"Test Patient","phone":"0123456789",
                     "identityNumber":"070521-10-1234"}
                    """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.fullName").value("Test Patient"));
        verify(gateway).request(eq(HttpMethod.POST), eq("/rest/v1/rpc/register_firebase_patient"),
                argThat(body -> body.get("p_firebase_uid").equals("firebase-uid")
                        && body.get("p_email").equals("patient@example.com")));
    }

    @Test
    void patientRegistrationRejectsMalformedIcBeforeDatabaseCall() throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                .header("Authorization", "Bearer firebase-token")
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"fullName":"Test Patient","phone":"0123456789",
                     "identityNumber":"70521-10-1234"}
                    """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("YYMMDD-SS-NNNN")));
        verifyNoInteractions(gateway);
    }

    @Test
    void loginEndpointIsRemovedBecauseFirebaseOwnsLogin() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void profileUsesVerifiedFirebaseUid() throws Exception {
        when(gateway.request(HttpMethod.POST, "/rest/v1/rpc/get_firebase_patient_profile",
                Map.of("p_firebase_uid", "firebase-uid"))).thenReturn(profile());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer firebase-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identityNumber").value("070521-10-1234"));
    }

    @Test
    void profileUpdateUsesVerifiedFirebaseUid() throws Exception {
        when(gateway.request(eq(HttpMethod.POST), eq("/rest/v1/rpc/update_firebase_patient_profile"), anyMap()))
                .thenReturn(profile());
        mvc.perform(patch("/api/v1/auth/me").header("Authorization", "Bearer firebase-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Updated Patient\",\"phone\":\"0123456789\"}"))
                .andExpect(status().isOk());
        verify(gateway).request(eq(HttpMethod.POST), eq("/rest/v1/rpc/update_firebase_patient_profile"),
                argThat(body -> body.get("p_firebase_uid").equals("firebase-uid")));
    }

    @Test
    void patientCannotUpdateClinic() throws Exception {
        mvc.perform(patch("/api/v1/auth/clinic").header("Authorization", "Bearer firebase-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"operatingHours\":\"Mon-Fri\"}"))
                .andExpect(status().isForbidden());
    }

    private static Map<String, Object> profile() {
        return Map.of("userId", "app-user-id", "email", "patient@example.com",
                "fullName", "Test Patient", "phone", "0123456789",
                "role", "PATIENT", "identityNumber", "070521-10-1234");
    }
}
