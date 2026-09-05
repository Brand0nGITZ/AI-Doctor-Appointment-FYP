package com.careLink.backend.service;

import org.springframework.web.multipart.MultipartFile;

public interface CredentialStorageService {
    String upload(String firebaseUid, MultipartFile file);
    void deleteQuietly(String objectPath);
}
