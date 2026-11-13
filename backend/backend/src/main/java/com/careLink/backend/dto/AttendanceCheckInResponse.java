package com.careLink.backend.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/** What the front desk sees after a check-in. */
public record AttendanceCheckInResponse(UUID appointmentId, String patientReference, String patientName,
                                        String clinicName, String doctorName, LocalDate date, LocalTime startTime,
                                        LocalTime endTime, int queueNumber, Instant checkedInAt, String message) {}
