package com.careLink.backend.auth;

import com.careLink.backend.service.FirebaseUserProvisioner;
import com.google.firebase.auth.UserMetadata;
import com.google.firebase.auth.UserRecord;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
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
    @MockitoBean FirebaseUserProvisioner accounts;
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
        verify(gateway).request(eq(HttpMethod.PATCH), eq("/rest/v1/patients?ic_number=eq.070521-10-1234"),
                eq(Map.of("date_of_birth", "2007-05-21")));
    }

    @Test
    void patientRegistrationRefusesUnder13() throws Exception {
        var twelve = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kuala_Lumpur")).minusYears(12);
        String ic = twelve.format(java.time.format.DateTimeFormatter.ofPattern("yyMMdd")) + "-10-1234";
        register("Test Patient", "0123456789", ic)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(PatientInputRules.MINIMUM_AGE_MESSAGE));
        verifyNoInteractions(gateway);
    }

    @Test
    void icYearsAfterThisYearAreThe1900s() {
        var today = java.time.LocalDate.of(2026, 11, 19);
        assertEquals(java.time.LocalDate.of(1927, 1, 1), PatientInputRules.birthDate("270101-10-1234", today));
        assertEquals(java.time.LocalDate.of(2007, 5, 21), PatientInputRules.birthDate("070521-10-1234", today));
        assertTrue(PatientInputRules.oldEnough(PatientInputRules.birthDate("131119-10-1234", today), today));
        assertFalse(PatientInputRules.oldEnough(PatientInputRules.birthDate("131120-10-1234", today), today));
        assertFalse(PatientInputRules.oldEnough(PatientInputRules.birthDate("261231-10-1234", today), today));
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
    void patientRegistrationRefusesImpossibleBirthDate() throws Exception {
        register("Test Patient", "0123456789", "999999-99-9999")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Check the birth date in your IC number."));
        verifyNoInteractions(gateway);
    }

    @Test
    void patientRegistrationRefusesNonEnglishOrSymbolNames() throws Exception {
        for (String name : List.of("12345", "<script>", "\u9648\u5927\u6587", "A")) {
            register(name, "0123456789", "070521-10-1234")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(PatientInputRules.NAME_MESSAGE));
        }
        verifyNoInteractions(gateway);
    }

    @Test
    void patientRegistrationRefusesAnythingButMalaysianPhones() throws Exception {
        for (String phone : List.of("abcde", "12345", "+65 9123 4567")) {
            register("Test Patient", phone, "070521-10-1234")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(PatientInputRules.PHONE_MESSAGE));
        }
        verifyNoInteractions(gateway);
    }

    @Test
    void patientRegistrationAcceptsLandlineAndTidiesNameSpaces() throws Exception {
        when(gateway.request(eq(HttpMethod.POST), eq("/rest/v1/rpc/register_firebase_patient"), anyMap()))
                .thenReturn(profile());
        register("  Muthu   A/L Raju ", "03-7788 2211", "000229-14-5678").andExpect(status().isCreated());
        verify(gateway).request(eq(HttpMethod.POST), eq("/rest/v1/rpc/register_firebase_patient"),
                argThat(body -> body.get("p_full_name").equals("Muthu A/L Raju")
                        && body.get("p_phone").equals("03-7788 2211")));
    }

    @Test
    void profileUpdateFollowsTheSameRules() throws Exception {
        mvc.perform(patch("/api/v1/auth/me").header("Authorization", "Bearer firebase-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Updated Patient\",\"phone\":\"abcde\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(PatientInputRules.PHONE_MESSAGE));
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
    void startAgainRemovesAnUnverifiedSignUp() throws Exception {
        UserRecord signUp = account(false, Instant.now());
        when(accounts.find("firebase-uid")).thenReturn(Optional.of(signUp));
        mvc.perform(delete("/api/v1/auth/me").header("Authorization", "Bearer firebase-token"))
                .andExpect(status().isNoContent());
        verify(gateway).request(HttpMethod.DELETE, "/rest/v1/app_users?role=eq.PATIENT&firebase_uid=eq.firebase-uid", null);
        verify(accounts).deleteQuietly("firebase-uid");
    }

    @Test
    void startAgainNeverRemovesAVerifiedAccount() throws Exception {
        UserRecord signUp = account(true, Instant.now());
        when(accounts.find("firebase-uid")).thenReturn(Optional.of(signUp));
        mvc.perform(delete("/api/v1/auth/me").header("Authorization", "Bearer firebase-token"))
                .andExpect(status().isConflict());
        verifyNoInteractions(gateway);
        verify(accounts, never()).deleteQuietly(any());
    }

    @Test
    void anIcHeldOverADayWithoutVerifyingGoesToTheNewSignUp() throws Exception {
        holdIc("old-uid", account(false, Instant.now().minus(Duration.ofHours(25))));
        when(gateway.request(eq(HttpMethod.POST), eq("/rest/v1/rpc/register_firebase_patient"), anyMap()))
                .thenReturn(profile());
        register("Test Patient", "0123456789", "070521-10-1234").andExpect(status().isCreated());
        verify(gateway).request(HttpMethod.DELETE, "/rest/v1/app_users?role=eq.PATIENT&firebase_uid=eq.old-uid", null);
        verify(accounts).deleteQuietly("old-uid");
    }

    @Test
    void anIcStaysWithAVerifiedOrRecentSignUp() throws Exception {
        for (UserRecord holder : List.of(account(true, Instant.now().minus(Duration.ofDays(30))),
                account(false, Instant.now().minus(Duration.ofHours(23))))) {
            holdIc("old-uid", holder);
            register("Test Patient", "0123456789", "070521-10-1234");
        }
        verify(gateway, never()).request(eq(HttpMethod.DELETE), anyString(), any());
        verify(accounts, never()).deleteQuietly(any());
    }

    private void holdIc(String uid, UserRecord holder) {
        when(gateway.request(HttpMethod.GET, "/rest/v1/patients?select=app_users(firebase_uid,role)&ic_number=eq.070521-10-1234", null))
                .thenReturn(List.of(Map.of("app_users", Map.of("firebase_uid", uid, "role", "PATIENT"))));
        when(accounts.find(uid)).thenReturn(Optional.of(holder));
    }

    private static UserRecord account(boolean verified, Instant created) {
        UserRecord record = mock(UserRecord.class);
        UserMetadata metadata = mock(UserMetadata.class);
        when(record.isEmailVerified()).thenReturn(verified);
        when(record.getUserMetadata()).thenReturn(metadata);
        when(metadata.getCreationTimestamp()).thenReturn(created.toEpochMilli());
        return record;
    }

    private ResultActions register(String name, String phone, String ic) throws Exception {
        return mvc.perform(post("/api/v1/auth/register")
                .header("Authorization", "Bearer firebase-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.builder().build().writeValueAsString(
                        Map.of("fullName", name, "phone", phone, "identityNumber", ic))));
    }

    private static Map<String, Object> profile() {
        return Map.of("userId", "app-user-id", "email", "patient@example.com",
                "fullName", "Test Patient", "phone", "0123456789",
                "role", "PATIENT", "identityNumber", "070521-10-1234");
    }
}
