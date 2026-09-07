package com.careLink.backend.auth;

import com.google.api.client.auth.openidconnect.IdToken;
import com.google.api.client.googleapis.auth.oauth2.GooglePublicKeysManager;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class FirebaseTokenVerifier {
    private static final String SECURE_TOKEN_KEYS_URL =
            "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com";
    private static final String IDENTITY_TOOLKIT_KEYS_URL =
            "https://www.googleapis.com/identitytoolkit/v3/relyingparty/publicKeys";
    private static final String IDENTITY_PLATFORM_ISSUER = "https://identitytoolkit.google.com/";

    private final FirebaseAuth firebaseAuth;
    private final String projectId;
    private final GooglePublicKeysManager secureTokenKeys;
    private final GooglePublicKeysManager identityToolkitKeys;
    private final GsonFactory jsonFactory = new GsonFactory();

    public FirebaseTokenVerifier(
            @Value("${firebase.project-id:}") String projectId,
            @Value("${firebase.service-account-path:}") String serviceAccountPath) {
        this.projectId = projectId;
        this.firebaseAuth = initialize(projectId, serviceAccountPath);
        this.secureTokenKeys = keysManager(SECURE_TOKEN_KEYS_URL);
        this.identityToolkitKeys = keysManager(IDENTITY_TOOLKIT_KEYS_URL);
    }

    private GooglePublicKeysManager keysManager(String url) {
        return new GooglePublicKeysManager.Builder(new NetHttpTransport(), jsonFactory)
                .setPublicCertsEncodedUrl(url)
                .build();
    }

    public FirebaseIdentity verify(String idToken) {
        if (firebaseAuth == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Configure Firebase Admin credentials on the backend first.");
        }
        if (usesIdentityPlatformIssuer(idToken)) {
            return verifyIdentityPlatformToken(idToken);
        }
        try {
            var token = firebaseAuth.verifyIdToken(idToken, false);
            return identity(token.getUid(), token.getEmail());
        } catch (FirebaseAuthException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Your Firebase session is invalid or expired.");
        }
    }

    private boolean usesIdentityPlatformIssuer(String idToken) {
        try {
            IdToken parsed = IdToken.parse(jsonFactory, idToken);
            return IDENTITY_PLATFORM_ISSUER.equals(parsed.getPayload().getIssuer());
        } catch (IOException exception) {
            return false;
        }
    }

    private FirebaseIdentity verifyIdentityPlatformToken(String idToken) {
        try {
            IdToken parsed = IdToken.parse(jsonFactory, idToken);
            boolean signatureValid = verifyWithAnyKey(parsed);
            String uid = parsed.getPayload().getSubject();
            if (uid == null || uid.isEmpty()) {
                uid = (String) parsed.getPayload().get("user_id");
            }
            long now = System.currentTimeMillis() / 1000;
            Object exp = parsed.getPayload().get("exp");
            boolean claimsValid = "RS256".equals(parsed.getHeader().getAlgorithm())
                    && parsed.getPayload().getAudienceAsList().contains(projectId)
                    && uid != null
                    && !uid.isEmpty()
                    && uid.length() <= 128
                    && exp instanceof Number expiry
                    && expiry.longValue() > now;
            if (!signatureValid || !claimsValid) {
                throw new IllegalArgumentException("Invalid token");
            }
            return identity(uid, (String) parsed.getPayload().get("email"));
        } catch (IOException | GeneralSecurityException | IllegalArgumentException | ClassCastException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Your Firebase session is invalid or expired.");
        }
    }

    private boolean verifyWithAnyKey(IdToken parsed)
            throws GeneralSecurityException, IOException {
        for (var key : secureTokenKeys.getPublicKeys()) {
            if (parsed.verifySignature(key)) return true;
        }
        for (var key : identityToolkitKeys.getPublicKeys()) {
            if (parsed.verifySignature(key)) return true;
        }
        return false;
    }

    private FirebaseIdentity identity(String uid, String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "The Firebase account must have an email address.");
        }
        return new FirebaseIdentity(uid, email);
    }

    private static FirebaseAuth initialize(String projectId, String serviceAccountPath) {
        if (projectId.isBlank() || serviceAccountPath.isBlank()) return null;
        try (var credentials = Files.newInputStream(Path.of(serviceAccountPath))) {
            var options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(credentials))
                    .setProjectId(projectId)
                    .build();
            var app = FirebaseApp.getApps().stream()
                    .filter(existing -> existing.getName().equals("carelink-backend"))
                    .findFirst()
                    .orElseGet(() -> FirebaseApp.initializeApp(options, "carelink-backend"));
            return FirebaseAuth.getInstance(app);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read Firebase service account credentials.", exception);
        }
    }
}
