package com.careLink.backend.auth;

import java.util.Map;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private final SupabaseGateway gateway;
    private final FirebaseTokenVerifier tokenVerifier;

    public AuthService(SupabaseGateway gateway, FirebaseTokenVerifier tokenVerifier) {
        this.gateway = gateway;
        this.tokenVerifier = tokenVerifier;
    }

    public Map<String, Object> register(String idToken, AuthRequests.Registration input) {
        if (!input.identityNumber().trim().matches("^[0-9]{6}-[0-9]{2}-[0-9]{4}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Patient IC must use YYMMDD-SS-NNNN format, for example 070521-10-1234.");
        }
        if (!PatientInputRules.hasRealBirthDate(input.identityNumber().trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Check the birth date in your IC number.");
        }
        var identity = tokenVerifier.verify(idToken);
        var profile = object(gateway.request(HttpMethod.POST,
                "/rest/v1/rpc/register_firebase_patient",
                Map.of("p_firebase_uid", identity.uid(), "p_email", identity.email(),
                        "p_full_name", PatientInputRules.tidyName(input.fullName()), "p_phone", input.phone().trim(),
                        "p_ic_number", input.identityNumber().trim())));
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

    public Map<String, Object> updateClinic(String idToken, AuthRequests.ClinicUpdate input) {
        tokenVerifier.verify(idToken);
        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Use the clinic staff application for clinic updates.");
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
