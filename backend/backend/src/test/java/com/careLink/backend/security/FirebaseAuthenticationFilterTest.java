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
}
