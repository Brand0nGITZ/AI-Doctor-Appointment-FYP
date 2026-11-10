package com.careLink.backend.dto;

import java.time.Instant;

/**
 * The patient's attendance QR with readable details to show beside it. {@code verificationHash} is the HMAC-SHA256
 * signature inside the QR; it is only present while the QR can be used.
 */
public record AttendanceQrResponse(String state, String payload, Instant validFrom, Instant validUntil,
                                   Instant checkedInAt, String message, String patientName, String clinicName,
                                   String verificationHash) {
    public AttendanceQrResponse(String state, String payload, Instant validFrom, Instant validUntil,
                                Instant checkedInAt, String message) {
        this(state, payload, validFrom, validUntil, checkedInAt, message, null, null, null);
    }

    public AttendanceQrResponse withDetails(String patientName, String clinicName) {
        String hash = payload == null ? null : payload.substring(payload.lastIndexOf('|') + 1);
        return new AttendanceQrResponse(state, payload, validFrom, validUntil, checkedInAt, message, patientName, clinicName, hash);
    }
}
