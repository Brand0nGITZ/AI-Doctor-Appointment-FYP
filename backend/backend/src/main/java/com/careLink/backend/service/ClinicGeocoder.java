package com.careLink.backend.service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Finds a clinic's map position from its address using OpenStreetMap's free Nominatim service. Tries the full
 * address first, then the postcode alone, which is accurate to a few kilometres. A failed lookup never blocks
 * registration: the clinic simply has no distance shown.
 */
@Service
public class ClinicGeocoder {
    private static final Logger log = LoggerFactory.getLogger(ClinicGeocoder.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    public record Coordinates(double latitude, double longitude) {}

    private final String baseUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final JsonMapper json = JsonMapper.builder().build();

    public ClinicGeocoder(@Value("${carelink.geocoding.base-url:https://nominatim.openstreetmap.org}") String baseUrl) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    public Optional<Coordinates> locate(String address, String city, String state, String postcode) {
        Optional<Coordinates> exact = search(Map.of("q", address + ", " + postcode + " " + city + ", " + state));
        return exact.isPresent() ? exact : search(Map.of("postalcode", postcode, "country", "Malaysia"));
    }

    private Optional<Coordinates> search(Map<String, String> query) {
        Map<String, String> params = new LinkedHashMap<>(query);
        params.put("format", "jsonv2");
        params.put("limit", "1");
        params.put("countrycodes", "my");
        String url = baseUrl + "/search?" + params.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        try {
            // Nominatim's usage policy requires an identifying User-Agent.
            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT)
                    .header("User-Agent", "CareLink-FYP/1.0 (clinic address lookup)").GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return Optional.empty();
            JsonNode results = json.readTree(response.body());
            if (!results.isArray() || results.isEmpty()) return Optional.empty();
            JsonNode first = results.get(0);
            return Optional.of(new Coordinates(Double.parseDouble(first.get("lat").asString()),
                    Double.parseDouble(first.get("lon").asString())));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (Exception exception) {
            log.warn("Clinic address lookup failed: {}", exception.getMessage());
            return Optional.empty();
        }
    }
}
