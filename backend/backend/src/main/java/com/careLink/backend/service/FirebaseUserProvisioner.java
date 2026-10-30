package com.careLink.backend.service;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.UserRecord;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.ObjectProvider;

@Component
public class FirebaseUserProvisioner {
    private final FirebaseAuth auth;

    public FirebaseUserProvisioner(ObjectProvider<FirebaseApp> app) {
        FirebaseApp configured = app.getIfAvailable();
        this.auth = configured == null ? null : FirebaseAuth.getInstance(configured);
    }

    public String create(String email, String password, String displayName) throws Exception {
        if (auth == null) throw new IllegalStateException("Firebase Admin is not configured.");
        UserRecord user = auth.createUser(new UserRecord.CreateRequest()
                .setEmail(email).setPassword(password).setDisplayName(displayName).setEmailVerified(false));
        return user.getUid();
    }

    public void deleteQuietly(String uid) {
        if (uid == null || auth == null) return;
        try { auth.deleteUser(uid); } catch (Exception ignored) { }
    }

    public void updatePassword(String uid, String password) throws Exception {
        if (auth == null) throw new IllegalStateException("Firebase Admin is not configured.");
        auth.updateUser(new UserRecord.UpdateRequest(uid).setPassword(password));
    }
}
