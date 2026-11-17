package com.careLink.backend.dto;

import java.time.Instant;

/** The patient's attendance QR with readable details to show beside it. */
public record AttendanceQrResponse(String state, String payload, Instant validFrom, Instant validUntil,
                                   Instant checkedInAt, String message, String patientName, String clinicName) {
    public AttendanceQrResponse(String state, String payload, Instant validFrom, Instant validUntil,
                                Instant checkedInAt, String message) {
        this(state, payload, validFrom, validUntil, checkedInAt, message, null, null);
    }

    public AttendanceQrResponse withDetails(String patientName, String clinicName) {
        return new AttendanceQrResponse(state, payload, validFrom, validUntil, checkedInAt, message, patientName, clinicName);
    }
}
