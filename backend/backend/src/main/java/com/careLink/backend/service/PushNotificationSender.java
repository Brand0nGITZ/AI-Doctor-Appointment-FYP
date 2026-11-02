package com.careLink.backend.service;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.*;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** Sends one push notification through Firebase Cloud Messaging. */
@Component
public class PushNotificationSender {
    private final ObjectProvider<FirebaseApp> firebaseApp;

    public PushNotificationSender(ObjectProvider<FirebaseApp> firebaseApp) { this.firebaseApp = firebaseApp; }

    public Result send(String token, String title, String body, Map<String, String> data) {
        FirebaseApp app = firebaseApp.getIfAvailable();
        if (app == null) return new Result(false, false, "Firebase is not configured on the server.");
        Message message = Message.builder()
                .setToken(token)
                .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                .putAllData(data)
                .setAndroidConfig(AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH).build())
                .build();
        try {
            FirebaseMessaging.getInstance(app).send(message);
            return new Result(true, false, null);
        } catch (FirebaseMessagingException error) {
            // Firebase reports these when the app was uninstalled or the token belongs to another project.
            boolean tokenInvalid = error.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED
                    || error.getMessagingErrorCode() == MessagingErrorCode.SENDER_ID_MISMATCH;
            return new Result(false, tokenInvalid, error.getMessagingErrorCode() + ": " + error.getMessage());
        }
    }

    public record Result(boolean sent, boolean tokenInvalid, String error) {}
}
