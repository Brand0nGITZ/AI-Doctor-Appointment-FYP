package com.careLink.backend.dto;

import com.careLink.backend.entity.ClinicScheduleException;
import java.time.*;

public record ClinicScheduleExceptionResponse(LocalDate date, boolean open, LocalTime startTime,
                                              LocalTime endTime, LocalTime breakStart, LocalTime breakEnd, String note,
                                              int slotsRemoved) {
    public static ClinicScheduleExceptionResponse from(ClinicScheduleException value) {
        return new ClinicScheduleExceptionResponse(value.getDate(), value.isOpen(), value.getStartTime(),
                value.getEndTime(), value.getBreakStart(), value.getBreakEnd(), value.getNote(), 0);
    }

    /** The same date, noting how many unbooked slots were removed because they no longer fit its hours. */
    public ClinicScheduleExceptionResponse withSlotsRemoved(int removed) {
        return new ClinicScheduleExceptionResponse(date, open, startTime, endTime, breakStart, breakEnd, note, removed);
    }
}
