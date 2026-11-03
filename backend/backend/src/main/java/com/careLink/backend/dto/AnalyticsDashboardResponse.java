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
        Instant refreshedAt
) {
    public record DailyCompleted(LocalDate date, long count) {}
}
