package com.careLink.backend.auth;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class SupabaseGateway {
    private final RestClient client;
    private final boolean configured;

    public SupabaseGateway(@Value("${supabase.url:}") String url,
                           @Value("${supabase.service-role-key:}") String key) {
        configured = !url.isBlank() && !key.isBlank();
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10)).build());
        factory.setReadTimeout(Duration.ofSeconds(20));
        var builder = RestClient.builder().baseUrl(url.isBlank() ? "https://unconfigured.invalid" : url)
                .defaultHeader("apikey", key)
                .requestFactory(factory);
        if (!key.startsWith("sb_secret_")) {
            builder.defaultHeader("Authorization", "Bearer " + key);
        }
        client = builder.build();
    }

    public Object request(HttpMethod method, String path, Map<String, ?> body) {
        if (!configured) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Set SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY on the backend first.");
        }
        try {
            var request = client.method(method).uri(path).contentType(MediaType.APPLICATION_JSON);
            if (body != null) request.body(body);
            return request.retrieve().body(Object.class);
        } catch (RestClientResponseException exception) {
            int status = exception.getStatusCode().value();
            if (status == 429) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many attempts. Please wait before trying again.");
            if (status == 401 || status == 403) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "The backend database credential is invalid.");
            String shown = patientMessage(exception.getResponseBodyAsString());
            if (shown != null) throw new ResponseStatusException(HttpStatus.valueOf(status), shown);
            if (status == 409 && exception.getResponseBodyAsString().contains("ic_number"))
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This IC number is already registered. Try logging in.");
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Database request failed. Check the Supabase migration, Auth configuration and service status.");
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Cannot reach Supabase. Please try again later.");
        }
    }

    private static final java.util.regex.Pattern PATIENT_MESSAGE =
            java.util.regex.Pattern.compile("\"message\"\\s*:\\s*\"CareLink: ((?:[^\"\\\\]|\\\\.)*)\"");

    /** A database function's message meant for the patient ("CareLink: ..."), or null for any other error. */
    static String patientMessage(String body) {
        if (body == null) return null;
        var matcher = PATIENT_MESSAGE.matcher(body);
        return matcher.find() ? matcher.group(1).replace("\\\"", "\"") : null;
    }
}
