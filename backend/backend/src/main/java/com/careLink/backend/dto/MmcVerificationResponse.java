package com.careLink.backend.dto;

import java.time.Instant;

public record MmcVerificationResponse(
        String status,
        boolean verified,
        String registrationType,
        String registrationNumber,
        String registeredName,
        String qualification,
        String graduatedFrom,
        Integer latestApcYear,
        String principalPlaceOfPractice,
        String sourceUrl,
        Instant checkedAt,
        String message
) {}
