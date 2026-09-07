package com.careLink.backend.service;

import com.careLink.backend.exception.ApiException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

@Service
public class SupabaseCredentialStorageService implements CredentialStorageService {
    private final RestClient restClient = RestClient.create();
    private final String projectUrl;
    private final String serviceRoleKey;
    private final String bucket;

    public SupabaseCredentialStorageService(@Value("${carelink.supabase.project-url}") String projectUrl,
                                            @Value("${carelink.supabase.service-role-key}") String serviceRoleKey,
                                            @Value("${carelink.supabase.credentials-bucket}") String bucket) {
        this.projectUrl = projectUrl.replaceAll("/+$", "");
        this.serviceRoleKey = serviceRoleKey;
        this.bucket = bucket;
    }

    @Override
    public String upload(String firebaseUid, MultipartFile file) {
        ensureConfigured();
        String extension = switch (file.getContentType() == null ? "" : file.getContentType()) {
            case MediaType.APPLICATION_PDF_VALUE -> ".pdf";
            case MediaType.IMAGE_JPEG_VALUE -> ".jpg";
            case MediaType.IMAGE_PNG_VALUE -> ".png";
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "Credential must be a PDF, JPEG, or PNG file.");
        };
        String path = "clinics/" + sanitize(firebaseUid) + "/credentials/" + UUID.randomUUID() + extension;
        try {
            restClient.post().uri(projectUrl + "/storage/v1/object/" + bucket + "/" + encodePath(path))
                    .header("apikey", serviceRoleKey).header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceRoleKey)
                    .contentType(MediaType.parseMediaType(file.getContentType())).header("x-upsert", "false")
                    .body(file.getBytes()).retrieve().toBodilessEntity();
            return path;
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Credential upload failed. Please try again.");
        }
    }

    @Override
    public CredentialFile download(String objectPath) {
        ensureConfigured();
        if (objectPath == null || objectPath.isBlank())
            throw new ApiException(HttpStatus.NOT_FOUND, "This clinic has no credential document.");
        try {
            byte[] content = restClient.get()
                    .uri(projectUrl + "/storage/v1/object/authenticated/" + bucket + "/" + encodePath(objectPath))
                    .header("apikey", serviceRoleKey).header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceRoleKey)
                    .retrieve().body(byte[].class);
            if (content == null) throw new IllegalStateException("Credential response was empty.");
            String filename = objectPath.substring(objectPath.lastIndexOf('/') + 1);
            return new CredentialFile(content, contentType(filename), filename);
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Credential document could not be retrieved.");
        }
    }

    @Override
    public void deleteQuietly(String objectPath) {
        if (projectUrl.isBlank() || serviceRoleKey.isBlank() || objectPath == null) return;
        try {
            restClient.delete().uri(projectUrl + "/storage/v1/object/" + bucket + "/" + encodePath(objectPath))
                    .header("apikey", serviceRoleKey).header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceRoleKey)
                    .retrieve().toBodilessEntity();
        } catch (Exception ignored) { }
    }

    private void ensureConfigured() {
        if (projectUrl.isBlank() || serviceRoleKey.isBlank())
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Supabase Storage is not configured.");
    }
    private String sanitize(String value) { return value.replaceAll("[^A-Za-z0-9_-]", "_"); }
    private String encodePath(String path) {
        return java.util.Arrays.stream(path.split("/"))
                .map(segment -> URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20"))
                .collect(java.util.stream.Collectors.joining("/"));
    }
    private MediaType contentType(String filename) {
        String lower = filename.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".pdf")) return MediaType.APPLICATION_PDF;
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG;
        return MediaType.IMAGE_JPEG;
    }
}
