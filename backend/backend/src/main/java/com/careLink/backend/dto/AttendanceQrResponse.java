package com.careLink.backend.dto;

import java.time.Instant;

public record AttendanceQrResponse(String state, String payload, Instant validFrom, Instant validUntil,
                                   Instant checkedInAt, String message) {}
