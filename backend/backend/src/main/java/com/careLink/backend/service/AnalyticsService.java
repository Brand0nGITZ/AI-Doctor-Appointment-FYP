package com.careLink.backend.service;

import com.careLink.backend.dto.AnalyticsDashboardResponse;
import com.careLink.backend.entity.Appointment;
import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.Invoice;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.InvoiceRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {
    private final ClinicAccessService access;
    private final AppointmentRepository appointments;
    private final InvoiceRepository invoices;

    public AnalyticsService(ClinicAccessService access, AppointmentRepository appointments,
                            InvoiceRepository invoices) {
        this.access = access; this.appointments = appointments; this.invoices = invoices;
    }

    @Transactional(readOnly = true)
    public AnalyticsDashboardResponse dashboard(ClinicPrincipal principal, LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 92)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid analytics date range of up to 93 days.");
        Clinic clinic = access.verifiedClinic(principal);
        List<Appointment> visits = appointments.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), from, to);
        List<Invoice> billed = invoices.findClinicInvoicesForVisits(clinic.getId(), from, to);
        Map<LocalDate, Long> completedByDate = visits.stream()
                .filter(visit -> "COMPLETED".equals(visit.getStatus()))
                .collect(Collectors.groupingBy(Appointment::getDate, Collectors.counting()));
        List<AnalyticsDashboardResponse.DailyCompleted> trend = from.datesUntil(to.plusDays(1))
                .map(date -> new AnalyticsDashboardResponse.DailyCompleted(date, completedByDate.getOrDefault(date, 0L)))
                .toList();
        long completed = completedByDate.values().stream().mapToLong(Long::longValue).sum();
        long cancelled = visits.stream().filter(visit -> "CANCELLED".equals(visit.getStatus()) || "REJECTED".equals(visit.getStatus())).count();
        long noShow = visits.stream().filter(visit -> "NO_SHOW".equals(visit.getStatus())).count();
        long upcoming = visits.stream().filter(visit -> "PENDING_REVIEW".equals(visit.getStatus()) || "WAITING".equals(visit.getStatus()) || "IN_CONSULTATION".equals(visit.getStatus())).count();
        // Revenue is money collected (paid invoices); unpaid invoices are reported separately as outstanding.
        BigDecimal revenue = billed.stream().filter(Invoice::isPaid).map(Invoice::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal outstanding = billed.stream().filter(invoice -> !invoice.isPaid()).map(Invoice::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int completionRate = visits.isEmpty() ? 0 : (int) Math.round(completed * 100.0 / visits.size());
        return new AnalyticsDashboardResponse(from, to, visits.size(), completed, noShow, cancelled,
                upcoming, revenue, outstanding, completionRate, trend, Instant.now());
    }
}
