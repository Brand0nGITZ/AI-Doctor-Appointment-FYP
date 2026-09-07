package com.careLink.backend.service;

public interface OcrProcessor {
    Result extract(String filename, String contentType, byte[] content);
    record Result(String text, String structuredData) {}
}
