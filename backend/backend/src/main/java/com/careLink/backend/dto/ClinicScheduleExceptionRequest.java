package com.careLink.backend.dto;

import jakarta.validation.constraints.Size;
import java.time.LocalTime;

public record ClinicScheduleExceptionRequest(boolean open, LocalTime startTime, LocalTime endTime,
                                             @Size(max = 200) String note) {}
