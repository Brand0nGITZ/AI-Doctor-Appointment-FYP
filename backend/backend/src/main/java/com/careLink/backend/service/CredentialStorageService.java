package com.careLink.backend.service;

import org.springframework.web.multipart.MultipartFile;

public interface CredentialStorageService {
    String upload(String firebaseUid, MultipartFile file);
    CredentialFile download(String objectPath);
    void deleteQuietly(String objectPath);
}
