package com.careLink.backend.dto;

import java.time.LocalDate;
import java.time.LocalTime;

/** What the page behind the patient's check-in QR shows. It is public, so the name is masked and it holds no medical details. */
public record AppointmentPageResponse(String patientName, String clinicName, String doctorName, LocalDate date,
                                      LocalTime startTime, LocalTime endTime, String reference, String status) {}
