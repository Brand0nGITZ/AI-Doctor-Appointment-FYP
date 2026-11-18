package com.careLink.backend.security;

import com.careLink.backend.exception.ApiException;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class FirebaseAdminTokenVerifier implements FirebaseTokenVerifier {
    private static final Logger log = LoggerFactory.getLogger(FirebaseAdminTokenVerifier.class);
    private final ObjectProvider<FirebaseApp> firebaseApp;
    public FirebaseAdminTokenVerifier(ObjectProvider<FirebaseApp> firebaseApp) { this.firebaseApp = firebaseApp; }

    @Override
    public VerifiedFirebaseToken verify(String idToken) {
        FirebaseApp app = firebaseApp.getIfAvailable();
        if (app == null) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Firebase Admin is not configured.");
        try {
            FirebaseToken token = FirebaseAuth.getInstance(app).verifyIdToken(idToken, false);
            String email = token.getEmail();
            if (email == null || email.isBlank()) throw new ApiException(HttpStatus.UNAUTHORIZED, "Firebase account has no email address.");
            return new VerifiedFirebaseToken(token.getUid(), email, false, token.isEmailVerified());
        } catch (FirebaseAuthException exception) {
            log.warn("Firebase ID token verification failed with code {}: {}", exception.getAuthErrorCode(), exception.getMessage());
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Firebase ID token is invalid or expired.");
        }
    }
}
