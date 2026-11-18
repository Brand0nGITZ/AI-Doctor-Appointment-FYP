package com.careLink.backend.security;

public record VerifiedFirebaseToken(String uid, String email, boolean disabled, boolean emailVerified) {}
