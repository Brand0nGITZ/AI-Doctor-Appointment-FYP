package com.careLink.backend.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record WalkInOptionsResponse(LocalDate date, LocalTime arrivalTime, int defaultDurationMinutes,
                                    List<DoctorOption> doctors) {
    public record DoctorOption(String doctorName, boolean available, List<AvailableTime> availableTimes) {}
    public record AvailableTime(UUID slotId, LocalTime startTime, LocalTime endTime) {}
}
