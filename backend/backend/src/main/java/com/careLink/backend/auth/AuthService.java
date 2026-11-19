package com.careLink.backend.auth;

import com.careLink.backend.service.FirebaseUserProvisioner;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private final SupabaseGateway gateway;
    private final FirebaseTokenVerifier tokenVerifier;
    private final FirebaseUserProvisioner accounts;

    /** How long a new sign-up may hold an IC number without verifying its email. */
    static final Duration UNVERIFIED_HOLD = Duration.ofHours(24);

    public AuthService(SupabaseGateway gateway, FirebaseTokenVerifier tokenVerifier, FirebaseUserProvisioner accounts) {
        this.gateway = gateway;
        this.tokenVerifier = tokenVerifier;
        this.accounts = accounts;
    }

    public Map<String, Object> register(String idToken, AuthRequests.Registration input) {
        if (!input.identityNumber().trim().matches("^[0-9]{6}-[0-9]{2}-[0-9]{4}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Patient IC must use YYMMDD-SS-NNNN format, for example 070521-10-1234.");
        }
        String ic = input.identityNumber().trim();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kuala_Lumpur"));
        LocalDate born = PatientInputRules.birthDate(ic, today);
        if (born == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Check the birth date in your IC number.");
        }
        if (!PatientInputRules.oldEnough(born, today)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, PatientInputRules.MINIMUM_AGE_MESSAGE);
        }
        var identity = tokenVerifier.verify(idToken);
        releaseIcHeldTooLongWithoutVerifying(ic, identity.uid());
        var profile = object(gateway.request(HttpMethod.POST,
                "/rest/v1/rpc/register_firebase_patient",
                Map.of("p_firebase_uid", identity.uid(), "p_email", identity.email(),
                        "p_full_name", PatientInputRules.tidyName(input.fullName()), "p_phone", input.phone().trim(),
                        "p_ic_number", ic)));
        // The sign-up function stores only the IC. The birth date gives the AI symptom check the patient's age.
        gateway.request(HttpMethod.PATCH, "/rest/v1/patients?ic_number=eq." + ic,
                Map.of("date_of_birth", born.toString()));
        return Map.of("message", "Patient account created.", "user", profile);
    }

    public Map<String, Object> profile(String idToken) {
        var identity = tokenVerifier.verify(idToken);
        return object(gateway.request(HttpMethod.POST,
                "/rest/v1/rpc/get_firebase_patient_profile",
                Map.of("p_firebase_uid", identity.uid())));
    }

    public Map<String, Object> updateProfile(String idToken, AuthRequests.ProfileUpdate input) {
        var identity = tokenVerifier.verify(idToken);
        return object(gateway.request(HttpMethod.POST,
                "/rest/v1/rpc/update_firebase_patient_profile",
                Map.of("p_firebase_uid", identity.uid(), "p_full_name", PatientInputRules.tidyName(input.fullName()),
                        "p_phone", input.phone().trim())));
    }

    /** "Wrong email? Start again": removes a patient sign-up whose email was never verified. */
    public void deleteUnverifiedAccount(String idToken) {
        var identity = tokenVerifier.verify(idToken);
        var account = accounts.find(identity.uid());
        if (account.isPresent() && account.get().isEmailVerified()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This email is already verified, so the account can't be removed here.");
        }
        deletePatientAccount(identity.uid());
    }

    /**
     * An IC number belongs to one patient. If the account holding it never verified its email within
     * {@link #UNVERIFIED_HOLD}, it is treated as abandoned (or someone else's IC typed by mistake) and removed,
     * so the real owner can sign up. Walk-in records with no login are left alone.
     */
    private void releaseIcHeldTooLongWithoutVerifying(String icNumber, String newUid) {
        if (!(gateway.request(HttpMethod.GET, "/rest/v1/patients?select=app_users(firebase_uid,role)&ic_number=eq."
                + icNumber, null) instanceof List<?> rows) || rows.isEmpty()) return;
        if (!(rows.get(0) instanceof Map<?, ?> row) || !(row.get("app_users") instanceof Map<?, ?> holder)) return;
        if (!"PATIENT".equals(holder.get("role")) || !(holder.get("firebase_uid") instanceof String holderUid)
                || holderUid.equals(newUid)) return;
        var account = accounts.find(holderUid);
        if (account.isPresent() && heldTooLongWithoutVerifying(account.get().isEmailVerified(),
                account.get().getUserMetadata().getCreationTimestamp(), Instant.now())) {
            deletePatientAccount(holderUid);
        }
    }

    static boolean heldTooLongWithoutVerifying(boolean emailVerified, long createdAtMillis, Instant now) {
        return !emailVerified && Instant.ofEpochMilli(createdAtMillis).plus(UNVERIFIED_HOLD).isBefore(now);
    }

    /** The patient row goes with the app user (ON DELETE CASCADE), then the Firebase login. */
    private void deletePatientAccount(String uid) {
        gateway.request(HttpMethod.DELETE, "/rest/v1/app_users?role=eq.PATIENT&firebase_uid=eq."
                + URLEncoder.encode(uid, StandardCharsets.UTF_8), null);
        accounts.deleteQuietly(uid);
    }

    public static String bearer(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")
                || authorization.substring(7).isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "A Firebase ID token is required.");
        }
        return authorization.substring(7);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> object(Object value) {
        if (!(value instanceof Map)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Patient profile is missing from the database.");
        }
        return (Map<String, Object>) value;
    }
}
