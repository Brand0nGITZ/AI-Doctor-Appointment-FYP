package com.careLink.backend.service;

import com.careLink.backend.exception.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class TemporaryPasswordCipher {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final byte[] CONTEXT = "carelink-doctor-temp-password-v1".getBytes(StandardCharsets.UTF_8);
    private final SecretKeySpec key;

    public TemporaryPasswordCipher(@Value("${carelink.temp-password-secret:}") String secret) {
        if (secret == null || secret.isBlank()) {
            this.key = null;
            return;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(CONTEXT);
            this.key = new SecretKeySpec(digest.digest(secret.getBytes(StandardCharsets.UTF_8)), "AES");
        } catch (Exception exception) {
            throw new IllegalStateException("Temporary-password encryption could not be initialized.", exception);
        }
    }

    public String encrypt(String plaintext) {
        requireKey();
        try {
            byte[] iv = new byte[12];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
            cipher.updateAAD(CONTEXT);
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] result = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, result, 0, iv.length);
            System.arraycopy(encrypted, 0, result, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(result);
        } catch (Exception exception) {
            throw new IllegalStateException("Temporary password could not be encrypted.", exception);
        }
    }

    public String decrypt(String encoded) {
        if (encoded == null) return null;
        requireKey();
        try {
            byte[] value = Base64.getDecoder().decode(encoded);
            byte[] iv = java.util.Arrays.copyOfRange(value, 0, 12);
            byte[] encrypted = java.util.Arrays.copyOfRange(value, 12, value.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            cipher.updateAAD(CONTEXT);
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "The saved temporary password cannot be opened. Reset the doctor password instead.");
        }
    }

    private void requireKey() {
        if (key == null) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "Temporary-password encryption is not configured.");
    }
}
