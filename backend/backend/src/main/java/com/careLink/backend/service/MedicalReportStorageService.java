package com.careLink.backend.service;

import com.careLink.backend.exception.ApiException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MedicalReportStorageService {
    private final RestClient client = RestClient.create();
    private final String projectUrl;
    private final String key;
    private final String bucket;

    public MedicalReportStorageService(@Value("${carelink.supabase.project-url}") String projectUrl,
            @Value("${carelink.supabase.service-role-key}") String key,
            @Value("${carelink.supabase.medical-reports-bucket:medical-reports}") String bucket) {
        this.projectUrl = projectUrl.replaceAll("/+$", "");
        this.key = key;
        this.bucket = bucket;
    }

    public String upload(String firebaseUid, MultipartFile file) {
        String resolvedType = validateAndGetContentType(file);
        String extension = switch (resolvedType) {
            case MediaType.APPLICATION_PDF_VALUE -> ".pdf";
            case MediaType.IMAGE_PNG_VALUE -> ".png";
            default -> ".jpg";
        };
        String path = "patients/" + firebaseUid.replaceAll("[^A-Za-z0-9_-]", "_")
                + "/reports/" + UUID.randomUUID() + extension;
        try {
            client.post().uri(projectUrl + "/storage/v1/object/" + bucket + "/" + encode(path))
                    .header("apikey", key).header(HttpHeaders.AUTHORIZATION, "Bearer " + key)
                    .header("x-upsert", "false").contentType(MediaType.parseMediaType(resolvedType))
                    .body(file.getBytes()).retrieve().toBodilessEntity();
            return path;
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Medical report upload failed.");
        }
    }

    public void delete(String path) {
        try {
            client.delete().uri(projectUrl + "/storage/v1/object/" + bucket + "/" + encode(path))
                    .header("apikey", key).header(HttpHeaders.AUTHORIZATION, "Bearer " + key)
                    .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException exception) {
            // The file is already gone, so the record must still be deletable.
            if (!isMissingObject(exception))
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Medical report file could not be deleted.");
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Medical report file could not be deleted.");
        }
    }

    /** Supabase Storage can report a missing object as HTTP 400 with a not_found body. */
    static boolean isMissingObject(HttpClientErrorException exception) {
        if (exception.getStatusCode().value() == 404) return true;
        String body = exception.getResponseBodyAsString().toLowerCase(Locale.ROOT);
        return exception.getStatusCode().value() == 400 && (body.contains("not_found") || body.contains("not found"));
    }

    public byte[] download(String path) {
        try {
            byte[] content = client.get().uri(projectUrl + "/storage/v1/object/" + bucket + "/" + encode(path))
                    .header("apikey", key).header(HttpHeaders.AUTHORIZATION, "Bearer " + key)
                    .retrieve().body(byte[].class);
            if (content == null) throw new IllegalStateException("Empty storage response");
            return content;
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Medical report file could not be opened.");
        }
    }

    public String validateAndGetContentType(MultipartFile file) {
        if (file.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Select a medical report file.");
        if (file.getSize() > 10L * 1024 * 1024)
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Medical report must not exceed 10 MB.");
        String resolvedType = contentType(file);
        if (!Set.of(MediaType.APPLICATION_PDF_VALUE, MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE)
                .contains(resolvedType))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Medical report must be a PDF, JPEG, or PNG file.");
        if (!hasExpectedSignature(file, resolvedType))
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "The selected file content does not match its PDF, JPEG, or PNG format.");
        return resolvedType;
    }

    private boolean hasExpectedSignature(MultipartFile file, String contentType) {
        try (var input = file.getInputStream()) {
            byte[] header = input.readNBytes(8);
            return switch (contentType) {
                case MediaType.APPLICATION_PDF_VALUE -> startsWith(header, new int[] {0x25, 0x50, 0x44, 0x46, 0x2D});
                case MediaType.IMAGE_PNG_VALUE -> startsWith(header,
                        new int[] {0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
                case MediaType.IMAGE_JPEG_VALUE -> startsWith(header, new int[] {0xFF, 0xD8, 0xFF});
                default -> false;
            };
        } catch (Exception exception) {
            return false;
        }
    }

    private boolean startsWith(byte[] content, int[] signature) {
        if (content.length < signature.length) return false;
        for (int index = 0; index < signature.length; index++)
            if ((content[index] & 0xFF) != signature[index]) return false;
        return true;
    }

    String contentType(MultipartFile file) {
        if (Set.of(MediaType.APPLICATION_PDF_VALUE, MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE)
                .contains(file.getContentType())) return file.getContentType();
        String name = Objects.requireNonNullElse(file.getOriginalFilename(), "").toLowerCase(Locale.ROOT);
        if (name.endsWith(".pdf")) return MediaType.APPLICATION_PDF_VALUE;
        if (name.endsWith(".png")) return MediaType.IMAGE_PNG_VALUE;
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return MediaType.IMAGE_JPEG_VALUE;
        return Objects.requireNonNullElse(file.getContentType(), "");
    }

    private String encode(String path) {
        return Arrays.stream(path.split("/"))
                .map(part -> URLEncoder.encode(part, StandardCharsets.UTF_8).replace("+", "%20"))
                .collect(java.util.stream.Collectors.joining("/"));
    }
}
