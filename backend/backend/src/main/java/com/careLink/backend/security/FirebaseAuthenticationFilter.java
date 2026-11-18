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
            VerifiedFirebaseToken token;
            try {
                token = verifier.verify(header.substring(7));
                if (token.disabled()) throw new IllegalArgumentException("Account is disabled.");
                ClinicPrincipal principal = new ClinicPrincipal(token.uid(), token.email());
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, java.util.List.of()));
            } catch (RuntimeException exception) {
                refuse(request, response, 401, "Unauthorized",
                        exception.getMessage() == null ? "Invalid authentication token." : exception.getMessage());
                return;
            }
            if (!token.emailVerified() && patientRouteNeedsVerifiedEmail(request.getMethod(), request.getRequestURI())) {
                refuse(request, response, 403, "Forbidden",
                        "Verify your email address first. Open the link we sent to " + token.email() + ".");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    /**
     * Patient app routes live under /api/v1. Clinic web only uses /api/v1/admin there, and its staff accounts are not
     * email-verified, so they are left alone. A new patient may still finish sign-up, load their profile and start again.
     */
    static boolean patientRouteNeedsVerifiedEmail(String method, String path) {
        if (!path.startsWith("/api/v1/") || path.startsWith("/api/v1/admin/")) return false;
        if (path.startsWith("/api/v1/auth/")) return "PATCH".equals(method);
        return true;
    }

    private void refuse(HttpServletRequest request, HttpServletResponse response, int status, String error, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), Map.of("timestamp", Instant.now().toString(), "status", status,
                "error", error, "message", message, "path", request.getRequestURI()));
    }
}
