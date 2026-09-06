package com.careLink.backend.security;

public interface FirebaseTokenVerifier {
    VerifiedFirebaseToken verify(String idToken);
}
