package com.careLink.backend.security;

import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class FirebaseAuthenticationFilter extends OncePerRequestFilter {
    private final FirebaseTokenVerifier verifier;
    private final ObjectMapper objectMapper;
    public FirebaseAuthenticationFilter(FirebaseTokenVerifier verifier, ObjectMapper objectMapper) { this.verifier = verifier; this.objectMapper = objectMapper; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                VerifiedFirebaseToken token = verifier.verify(header.substring(7));
                if (token.disabled()) throw new IllegalArgumentException("Account is disabled.");
                ClinicPrincipal principal = new ClinicPrincipal(token.uid(), token.email());
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, java.util.List.of()));
            } catch (RuntimeException exception) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                objectMapper.writeValue(response.getOutputStream(), Map.of("timestamp", Instant.now().toString(), "status", 401,
                        "error", "Unauthorized", "message", exception.getMessage() == null ? "Invalid authentication token." : exception.getMessage(), "path", request.getRequestURI()));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
