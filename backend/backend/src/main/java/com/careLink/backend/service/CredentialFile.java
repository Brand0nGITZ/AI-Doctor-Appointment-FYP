package com.careLink.backend.service;

import org.springframework.http.MediaType;

public record CredentialFile(byte[] content, MediaType contentType, String filename) {}
