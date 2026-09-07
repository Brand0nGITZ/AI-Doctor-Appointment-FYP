package com.careLink.backend.service;

import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.MediaType;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

@Service
public class PaddleOcrClient implements OcrProcessor {
    private final RestClient client;

    public PaddleOcrClient(@Value("${ocr.service-url:http://localhost:8001}") String serviceUrl) {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofMinutes(3));
        client = RestClient.builder().baseUrl(serviceUrl).requestFactory(requestFactory).build();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Result extract(String filename, String contentType, byte[] content) {
        var body = new LinkedMultiValueMap<String, Object>();
        var resource = new ByteArrayResource(content) {
            @Override public String getFilename() { return filename; }
        };
        var partHeaders = new HttpHeaders();
        partHeaders.setContentType(MediaType.parseMediaType(contentType));
        body.add("file", new HttpEntity<>(resource, partHeaders));
        Map<String, Object> response = client.post().uri("/ocr")
                .contentType(MediaType.MULTIPART_FORM_DATA).body(body).retrieve().body(Map.class);
        if (response == null || !(response.get("text") instanceof String text))
            throw new IllegalStateException("OCR service returned no text result.");
        Object structured = response.get("structuredData");
        return new Result(text, structured == null ? "{}" : structured.toString());
    }
}
