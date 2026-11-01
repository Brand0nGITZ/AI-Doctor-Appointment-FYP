package com.careLink.backend.dto;

import com.careLink.backend.entity.ClinicScheduleException;
import java.time.*;

public record ClinicScheduleExceptionResponse(LocalDate date, boolean open, LocalTime startTime,
                                              LocalTime endTime, String note) {
    public static ClinicScheduleExceptionResponse from(ClinicScheduleException value) {
        return new ClinicScheduleExceptionResponse(value.getDate(), value.isOpen(), value.getStartTime(),
                value.getEndTime(), value.getNote());
    }
}
