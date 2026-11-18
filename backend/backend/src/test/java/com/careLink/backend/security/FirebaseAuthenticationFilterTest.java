package com.careLink.backend.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;

class FirebaseAuthenticationFilterTest {
    @Test void invalidTokenReturnsUnauthorized() throws Exception {
        FirebaseTokenVerifier verifier = mock(FirebaseTokenVerifier.class);
        when(verifier.verify("bad-token")).thenThrow(new IllegalArgumentException("Invalid token"));
        FirebaseAuthenticationFilter filter = new FirebaseAuthenticationFilter(verifier, new ObjectMapper());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/clinics/me");
        request.addHeader("Authorization", "Bearer bad-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request, response, chain);
        assertEquals(401, response.getStatus());
        verifyNoInteractions(chain);
    }

    @Test void anUnverifiedPatientIsStoppedAtPatientRoutes() throws Exception {
        FirebaseTokenVerifier verifier = mock(FirebaseTokenVerifier.class);
        when(verifier.verify("new-patient")).thenReturn(new VerifiedFirebaseToken("uid", "new@example.com", false, false));
        FirebaseAuthenticationFilter filter = new FirebaseAuthenticationFilter(verifier, new ObjectMapper());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/patient-booking/doctors");
        request.addHeader("Authorization", "Bearer new-patient");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request, response, chain);
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("Open the link we sent to new@example.com."));
        verifyNoInteractions(chain);
    }

    @Test void onlyPatientRoutesNeedAVerifiedEmail() {
        assertTrue(FirebaseAuthenticationFilter.patientRouteNeedsVerifiedEmail("GET", "/api/v1/patient-booking/doctors"));
        assertTrue(FirebaseAuthenticationFilter.patientRouteNeedsVerifiedEmail("POST", "/api/v1/triage/chats"));
        assertTrue(FirebaseAuthenticationFilter.patientRouteNeedsVerifiedEmail("GET", "/api/v1/payments/invoices"));
        assertTrue(FirebaseAuthenticationFilter.patientRouteNeedsVerifiedEmail("PATCH", "/api/v1/auth/me"));
        // Finishing sign-up, loading the profile and starting again still work.
        assertFalse(FirebaseAuthenticationFilter.patientRouteNeedsVerifiedEmail("POST", "/api/v1/auth/register"));
        assertFalse(FirebaseAuthenticationFilter.patientRouteNeedsVerifiedEmail("GET", "/api/v1/auth/me"));
        assertFalse(FirebaseAuthenticationFilter.patientRouteNeedsVerifiedEmail("DELETE", "/api/v1/auth/me"));
        // Clinic web staff accounts are not email-verified.
        assertFalse(FirebaseAuthenticationFilter.patientRouteNeedsVerifiedEmail("GET", "/api/v1/admin/me"));
        assertFalse(FirebaseAuthenticationFilter.patientRouteNeedsVerifiedEmail("GET", "/api/clinics/me"));
    }
}
