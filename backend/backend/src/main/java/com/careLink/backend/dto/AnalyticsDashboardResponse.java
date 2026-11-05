package com.careLink.backend.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record AnalyticsDashboardResponse(
        LocalDate from,
        LocalDate to,
        long appointments,
        long completed,
        long noShow,
        long cancelled,
        long upcoming,
        BigDecimal revenue,
        BigDecimal outstanding,
        int completionRate,
        List<DailyCompleted> dailyCompleted,
        Instant refreshedAt,
        List<HourlyDemand> hourlyDemand,
        List<Integer> peakHours,
        List<WeekdayDemand> weekdayDemand,
        List<String> busiestDays,
        long slotsOffered,
        long slotsBooked,
        int slotUtilization,
        int noShowRate,
        int cancellationRate,
        long checkedIn,
        long checkInDue,
        long onlineBookings,
        long walkIns,
        Integer averageWaitMinutes,
        Integer averageConsultationMinutes,
        List<DoctorWorkload> doctorWorkload,
        List<DiagnosisCount> topDiagnoses
) {
    public record DailyCompleted(LocalDate date, long count) {}
    public record HourlyDemand(int hour, long appointments, long noShows, long slotsOffered) {}
    public record WeekdayDemand(String day, long appointments) {}
    public record DoctorWorkload(String doctorName, long appointments, long completed, long noShows) {}
    public record DiagnosisCount(String diagnosis, long count) {}
}
