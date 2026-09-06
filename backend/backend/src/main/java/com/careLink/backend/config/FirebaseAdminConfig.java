package com.careLink.backend.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;

@Configuration
@Profile("!prototype & !test")
public class FirebaseAdminConfig {
    @Bean
    @Conditional(FirebaseServiceAccountConfigured.class)
    FirebaseApp firebaseApp(@Value("${carelink.firebase.service-account-path}") String serviceAccountPath) throws IOException {
        try (var credentials = Files.newInputStream(Path.of(serviceAccountPath))) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(credentials))
                    .build();
            return FirebaseApp.getApps().stream()
                    .filter(app -> "[DEFAULT]".equals(app.getName()))
                    .findFirst()
                    .orElseGet(() -> FirebaseApp.initializeApp(options));
        }
    }
}
