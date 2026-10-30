package com.careLink.backend.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record DoctorDashboardResponse(UUID staffId, String doctorName, String clinicName, LocalDate date,
                                      long total, long waiting, long completed, AppointmentResponse currentPatient,
                                      List<AppointmentResponse> appointments) {}
