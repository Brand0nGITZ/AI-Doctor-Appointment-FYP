package com.careLink.backend.service;

import com.careLink.backend.dto.MmcVerificationRequest;
import com.careLink.backend.dto.MmcVerificationResponse;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class MmcVerificationService {
    private static final Duration CACHE_DURATION = Duration.ofMinutes(10);
    private static final Pattern DETAIL_PATH = Pattern.compile("/viewDoctor/(\\d+)/search");
    private static final Pattern LEADING_TITLES = Pattern.compile(
            "^(?:(?:DR|DOCTOR|PROF|PROFESSOR|ASSOCIATE PROFESSOR|ASSOC PROF|DATUK|DATO|DATIN|TAN SRI|PUAN SRI)\\s+)+");
    private static final int MAX_RESULT_CANDIDATES = 5;

    private final String baseUrl;
    private final PageFetcher pages;
    private final Map<String, CachedRecord> cache = new ConcurrentHashMap<>();

    @Autowired
    public MmcVerificationService(@Value("${carelink.mmc.base-url:https://merits.mmc.gov.my}") String baseUrl) {
        this(baseUrl, new HttpPageFetcher());
    }

    MmcVerificationService(String baseUrl, PageFetcher pages) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.pages = pages;
    }

    public MmcVerificationResponse verify(MmcVerificationRequest request) {
        String type = request.registrationType().trim().toUpperCase(Locale.ROOT);
        String registration = request.registrationNumber().trim();
        Instant checkedAt = Instant.now();
        try {
            Optional<MmcRecord> found = lookup(type, registration);
            if (found.isEmpty()) {
                return response("NOT_FOUND", false, type, registration, null, checkedAt,
                        "No matching MMC registration was found. Check the registration type and number.");
            }
            MmcRecord record = found.get();
            boolean nameMatches = normalizedName(request.fullName()).equals(normalizedName(record.registeredName()));
            if (!nameMatches) {
                return response("NAME_MISMATCH", false, type, registration, record, checkedAt,
                        "The registration number exists, but the name does not match the MMC record.");
            }
            return response("VERIFIED", true, type, registration, record, checkedAt,
                    "MMC identity verified. You can create this doctor account.");
        } catch (MmcUnavailableException exception) {
            return response("UNAVAILABLE", false, type, registration, null, checkedAt,
                    "MMC verification is temporarily unavailable. Retry or open the official MMC search for manual checking.");
        }
    }

    private Optional<MmcRecord> lookup(String type, String registration) {
        String key = type + ":" + normalizedRegistration(registration);
        CachedRecord cached = cache.get(key);
        if (cached != null && cached.cachedAt().plus(CACHE_DURATION).isAfter(Instant.now())) return cached.record();

        Optional<MmcRecord> result = fetchRecord(type, registration);
        cache.put(key, new CachedRecord(result, Instant.now()));
        return result;
    }

    private Optional<MmcRecord> fetchRecord(String type, String registration) {
        String parameter = switch (type) {
            case "FULL" -> "full";
            case "PROVISIONAL" -> "provisional";
            case "TPC" -> "tpc";
            default -> throw new IllegalArgumentException("Unsupported MMC registration type.");
        };
        String action = switch (type) { case "FULL" -> "4"; case "PROVISIONAL" -> "5"; default -> "7"; };
        String searchUrl = baseUrl + "/search/registeredDoctor?tindakanSiasatan=" + action + "&" + parameter
                + "=" + URLEncoder.encode(registration, StandardCharsets.UTF_8);
        Document search = Jsoup.parse(fetch(searchUrl), searchUrl);

        int inspected = 0;
        for (Element row : search.select("table tbody tr")) {
            if (inspected++ >= MAX_RESULT_CANDIDATES) break;
            Element link = row.selectFirst("a[onClick*=/viewDoctor/]");
            if (link == null) continue;
            Matcher matcher = DETAIL_PATH.matcher(link.attr("onClick"));
            if (!matcher.find()) continue;
            String detailUrl = baseUrl + matcher.group();
            MmcRecord record = parseDetail(Jsoup.parse(fetch(detailUrl), detailUrl), type, detailUrl);
            if (record != null && normalizedRegistration(record.registrationNumber())
                    .equals(normalizedRegistration(registration))) return Optional.of(record);
        }
        return Optional.empty();
    }

    static MmcRecord parseDetail(Document detail, String type, String sourceUrl) {
        String registeredName = labelValue(detail, "Full Name");
        String registrationNumber = switch (type) {
            case "FULL" -> labelValue(detail, "Full Registration Number");
            case "PROVISIONAL" -> labelValue(detail, "Provisional Registration Number");
            case "TPC" -> labelValueContaining(detail, "TPC");
            default -> null;
        };
        if (blank(registeredName) || blank(registrationNumber) || "-".equals(registrationNumber)) return null;

        Integer latestApcYear = null;
        String principalPlace = null;
        for (Element table : detail.select("table")) {
            if (!table.select("th").text().toUpperCase(Locale.ROOT).contains("APC YEAR")) continue;
            for (Element row : table.select("tbody tr")) {
                List<Element> cells = row.select("td");
                if (cells.size() < 4) continue;
                try {
                    latestApcYear = Integer.valueOf(cells.get(1).text().trim());
                    principalPlace = clean(cells.get(3).text());
                    break;
                } catch (NumberFormatException ignored) { /* Continue to the next APC row. */ }
            }
            break;
        }
        return new MmcRecord(type, registrationNumber, registeredName,
                clean(labelValue(detail, "Qualification")), clean(labelValue(detail, "Graduated of")),
                latestApcYear, principalPlace, sourceUrl);
    }

    private String fetch(String url) {
        try { return pages.get(URI.create(url)); }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new MmcUnavailableException(exception);
        } catch (IOException | RuntimeException exception) {
            throw new MmcUnavailableException(exception);
        }
    }

    private static MmcVerificationResponse response(String status, boolean verified, String type,
                                                    String registration, MmcRecord record, Instant checkedAt,
                                                    String message) {
        return new MmcVerificationResponse(status, verified, type, registration,
                record == null ? null : record.registeredName(), record == null ? null : record.qualification(),
                record == null ? null : record.graduatedFrom(), record == null ? null : record.latestApcYear(),
                record == null ? null : record.principalPlaceOfPractice(), record == null ? null : record.sourceUrl(),
                checkedAt, message);
    }

    private static String labelValue(Document document, String label) {
        for (Element element : document.select("label"))
            if (element.text().trim().equalsIgnoreCase(label)) return element.attr("for").trim();
        return null;
    }

    private static String labelValueContaining(Document document, String label) {
        for (Element element : document.select("label"))
            if (element.text().toUpperCase(Locale.ROOT).contains(label.toUpperCase(Locale.ROOT)))
                return element.attr("for").trim();
        return null;
    }

    private static String normalizedName(String value) {
        String normalized = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", " ").trim();
        return LEADING_TITLES.matcher(normalized).replaceFirst("").replaceAll("\\s+", " ");
    }

    private static String normalizedRegistration(String value) {
        return (value == null ? "" : value).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static String clean(String value) { return blank(value) ? null : value.trim(); }

    interface PageFetcher { String get(URI uri) throws IOException, InterruptedException; }

    private static final class HttpPageFetcher implements PageFetcher {
        private static final int MAX_PAGE_SIZE = 2_000_000;
        private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL).build();

        @Override public String get(URI uri) throws IOException, InterruptedException {
            HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                    .header("Accept", "text/html,application/xhtml+xml")
                    .header("User-Agent", "CareLink-FYP/1.0 doctor-verification")
                    .GET().build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300 || response.body().length() > MAX_PAGE_SIZE)
                throw new IOException("MMC returned an unusable response.");
            return response.body();
        }
    }

    record MmcRecord(String registrationType, String registrationNumber, String registeredName,
                     String qualification, String graduatedFrom, Integer latestApcYear,
                     String principalPlaceOfPractice, String sourceUrl) {}
    private record CachedRecord(Optional<MmcRecord> record, Instant cachedAt) {}
    private static final class MmcUnavailableException extends RuntimeException {
        private MmcUnavailableException(Throwable cause) { super(cause); }
    }
}
