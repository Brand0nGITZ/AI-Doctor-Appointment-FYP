package com.careLink.backend.dto;

import jakarta.validation.constraints.Size;
import java.time.LocalTime;

public record ClinicScheduleExceptionRequest(boolean open, LocalTime startTime, LocalTime endTime,
                                             LocalTime breakStart, LocalTime breakEnd,
                                             @Size(max = 200) String note) {
    public ClinicScheduleExceptionRequest(boolean open, LocalTime startTime, LocalTime endTime, String note) {
        this(open, startTime, endTime, null, null, note);
    }
}
