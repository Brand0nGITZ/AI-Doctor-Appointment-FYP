package com.careLink.backend.config;

import com.careLink.backend.security.FirebaseAuthenticationFilter;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;

@Configuration
@Profile("!prototype & !test")
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, FirebaseAuthenticationFilter filter) throws Exception {
        http.csrf(csrf -> csrf.disable()).cors(cors -> {}).authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/v1/triage/**", "/error").permitAll()
                // Clinics fill in the registration form from their SSM document before their account exists.
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/clinic-registration/ssm-extract").permitAll()
                // Stripe cannot send a Firebase token; the webhook verifies Stripe's signature instead.
                .requestMatchers("/api/v1/payments/stripe/webhook", "/payments/return").permitAll()
                // A phone that scans a check-in QR has no login; the signed link is checked instead.
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/appointment/*").permitAll()
                .anyRequest().authenticated())
                .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, exception) ->
                        response.sendError(401, "A valid Firebase ID token is required.")))
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${carelink.clinic-web-origin}") String origins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(origins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
