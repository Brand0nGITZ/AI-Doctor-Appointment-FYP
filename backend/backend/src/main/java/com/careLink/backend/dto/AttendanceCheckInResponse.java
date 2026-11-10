package com.careLink.backend.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * What the front desk sees after a check-in. {@code verificationHash} is the HMAC-SHA256 signature carried in the
 * patient's QR, so staff can match it against the code shown in the patient's app.
 */
public record AttendanceCheckInResponse(UUID appointmentId, String patientReference, String patientName,
                                        String clinicName, String doctorName, LocalDate date, LocalTime startTime,
                                        LocalTime endTime, int queueNumber, Instant checkedInAt, String verificationHash,
                                        String message) {}
