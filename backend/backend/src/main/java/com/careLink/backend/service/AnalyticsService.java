package com.careLink.backend.service;

import com.careLink.backend.dto.AnalyticsDashboardResponse;
import com.careLink.backend.entity.Appointment;
import com.careLink.backend.entity.AppointmentSlot;
import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.Invoice;
import com.careLink.backend.entity.Treatment;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.AppointmentSlotRepository;
import com.careLink.backend.repository.InvoiceRepository;
import com.careLink.backend.repository.TreatmentRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {
    private static final int TOP_DIAGNOSES = 5;
    private final ClinicAccessService access;
    private final AppointmentRepository appointments;
    private final InvoiceRepository invoices;
    private final AppointmentSlotRepository slots;
    private final TreatmentRepository treatments;

    public AnalyticsService(ClinicAccessService access, AppointmentRepository appointments,
                            InvoiceRepository invoices, AppointmentSlotRepository slots, TreatmentRepository treatments) {
        this.access = access; this.appointments = appointments; this.invoices = invoices;
        this.slots = slots; this.treatments = treatments;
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

        // Demand means appointments the clinic expected to see, so cancelled and rejected requests are left out.
        List<Appointment> demand = visits.stream()
                .filter(visit -> !"CANCELLED".equals(visit.getStatus()) && !"REJECTED".equals(visit.getStatus())).toList();
        List<AppointmentSlot> offered = slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), from, to)
                .stream().filter(slot -> slot.isAvailable() || slot.getBookedCount() > 0).toList();
        OpeningWindow window = openingWindow(clinic);
        List<AnalyticsDashboardResponse.HourlyDemand> hourly = hourlyDemand(demand, offered, window);
        long outsideHours = window == null ? 0 : demand.stream().filter(visit -> !window.includes(visit.getStartTime().getHour())).count();
        List<AnalyticsDashboardResponse.WeekdayDemand> weekdays = Arrays.stream(DayOfWeek.values())
                .map(day -> new AnalyticsDashboardResponse.WeekdayDemand(day.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
                        demand.stream().filter(visit -> visit.getDate().getDayOfWeek() == day).count())).toList();
        long slotsOffered = offered.stream().mapToLong(AppointmentSlot::getCapacity).sum();
        long slotsBooked = offered.stream().mapToLong(AppointmentSlot::getBookedCount).sum();
        // Check-in applies to approved online bookings once the visit has ended or the patient has arrived.
        List<Appointment> checkInDue = visits.stream().filter(visit -> "ONLINE".equals(visit.getBookingSource())
                && visit.getAttendanceQrIssuedAt() != null && (visit.getAttendanceCheckedInAt() != null
                || "COMPLETED".equals(visit.getStatus()) || "NO_SHOW".equals(visit.getStatus()))).toList();

        return new AnalyticsDashboardResponse(from, to, visits.size(), completed, noShow, cancelled,
                upcoming, revenue, outstanding, completionRate, trend, Instant.now(),
                hourly, topKeys(hourly, AnalyticsDashboardResponse.HourlyDemand::appointments, AnalyticsDashboardResponse.HourlyDemand::hour),
                weekdays, topKeys(weekdays, AnalyticsDashboardResponse.WeekdayDemand::appointments, AnalyticsDashboardResponse.WeekdayDemand::day),
                slotsOffered, slotsBooked, percent(slotsBooked, slotsOffered),
                percent(noShow, completed + noShow), percent(cancelled, visits.size()),
                checkInDue.stream().filter(visit -> visit.getAttendanceCheckedInAt() != null).count(), checkInDue.size(),
                visits.stream().filter(visit -> "ONLINE".equals(visit.getBookingSource())).count(),
                visits.stream().filter(visit -> "WALK_IN".equals(visit.getBookingSource())).count(),
                averageMinutes(visits.stream().map(visit -> minutesBetween(visit.getArrivalTime(), visit.getConsultationStartedAt()))),
                averageMinutes(visits.stream().map(visit -> minutesBetween(visit.getConsultationStartedAt(), visit.getConsultationCompletedAt()))),
                doctorWorkload(demand), topDiagnoses(treatments.findByClinicIdAndVisitDateBetween(clinic.getId(), from, to)),
                window == null ? null : window.first(), window == null ? null : window.last(), outsideHours);
    }

    /** The hours the clinic opens across its weekly schedule, and the hours a lunch break fully covers. */
    record OpeningWindow(int first, int last, Set<Integer> lunchHours) {
        boolean includes(int hour) { return hour >= first && hour <= last; }
    }

    static OpeningWindow openingWindow(Clinic clinic) {
        Integer first = null, last = null;
        Set<Integer> lunch = new HashSet<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            var hours = ClinicHours.weekly(clinic.getOperatingHours(), clinic.getBreakHours(), day);
            if (hours.isEmpty()) continue;
            int open = hours.get().start().getHour();
            int close = hours.get().end().minusMinutes(1).getHour();
            first = first == null ? open : Math.min(first, open);
            last = last == null ? close : Math.max(last, close);
            if (hours.get().hasBreak())
                for (int hour = 0; hour < 24; hour++)
                    if (!hours.get().breakStart().isAfter(LocalTime.of(hour, 0))
                            && (hour == 23 || !hours.get().breakEnd().isBefore(LocalTime.of(hour + 1, 0)))) lunch.add(hour);
        }
        return first == null ? null : new OpeningWindow(first, last, lunch);
    }

    /**
     * Every hour the clinic is open, so quiet hours still show as gaps and nothing appears before opening.
     * Without readable opening hours, it falls back to the first and last hour with an appointment or a slot.
     */
    private static List<AnalyticsDashboardResponse.HourlyDemand> hourlyDemand(List<Appointment> demand, List<AppointmentSlot> offered,
                                                                             OpeningWindow window) {
        Map<Integer, Long> booked = demand.stream().collect(Collectors.groupingBy(visit -> visit.getStartTime().getHour(), Collectors.counting()));
        Map<Integer, Long> noShows = demand.stream().filter(visit -> "NO_SHOW".equals(visit.getStatus()))
                .collect(Collectors.groupingBy(visit -> visit.getStartTime().getHour(), Collectors.counting()));
        Map<Integer, Long> capacity = offered.stream().collect(Collectors.groupingBy(slot -> slot.getStartTime().getHour(),
                Collectors.summingLong(AppointmentSlot::getCapacity)));
        if (window != null) return IntStream.rangeClosed(window.first(), window.last())
                .mapToObj(hour -> new AnalyticsDashboardResponse.HourlyDemand(hour, booked.getOrDefault(hour, 0L),
                        noShows.getOrDefault(hour, 0L), capacity.getOrDefault(hour, 0L), window.lunchHours().contains(hour))).toList();
        List<Integer> hours = Stream.concat(booked.keySet().stream(), capacity.keySet().stream()).sorted().toList();
        if (hours.isEmpty()) return List.of();
        return IntStream.rangeClosed(hours.get(0), hours.get(hours.size() - 1))
                .mapToObj(hour -> new AnalyticsDashboardResponse.HourlyDemand(hour, booked.getOrDefault(hour, 0L),
                        noShows.getOrDefault(hour, 0L), capacity.getOrDefault(hour, 0L))).toList();
    }

    /** The keys sharing the highest count, or nothing when no appointment was counted. */
    private static <T, K> List<K> topKeys(Collection<T> items, Function<T, Long> count, Function<T, K> key) {
        long highest = items.stream().mapToLong(count::apply).max().orElse(0);
        return highest == 0 ? List.of() : items.stream().filter(item -> count.apply(item) == highest).map(key).toList();
    }

    private static int percent(long part, long whole) {
        return whole == 0 ? 0 : (int) Math.round(part * 100.0 / whole);
    }

    private static Long minutesBetween(Instant start, Instant end) {
        if (start == null || end == null || end.isBefore(start)) return null;
        return Duration.between(start, end).toMinutes();
    }

    private static Integer averageMinutes(Stream<Long> minutes) {
        OptionalDouble average = minutes.filter(value -> value != null).mapToLong(Long::longValue).average();
        return average.isPresent() ? (int) Math.round(average.getAsDouble()) : null;
    }

    private static List<AnalyticsDashboardResponse.DoctorWorkload> doctorWorkload(List<Appointment> demand) {
        return demand.stream().collect(Collectors.groupingBy(Appointment::getDoctorName)).entrySet().stream()
                .map(entry -> new AnalyticsDashboardResponse.DoctorWorkload(entry.getKey(), entry.getValue().size(),
                        entry.getValue().stream().filter(visit -> "COMPLETED".equals(visit.getStatus())).count(),
                        entry.getValue().stream().filter(visit -> "NO_SHOW".equals(visit.getStatus())).count()))
                .sorted(Comparator.comparingLong(AnalyticsDashboardResponse.DoctorWorkload::appointments).reversed()
                        .thenComparing(AnalyticsDashboardResponse.DoctorWorkload::doctorName)).toList();
    }

    /** Diagnoses are free text, so spelling that differs only by case or spacing is counted together. */
    private static List<AnalyticsDashboardResponse.DiagnosisCount> topDiagnoses(List<Treatment> visits) {
        Map<String, String> labels = new LinkedHashMap<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Treatment visit : visits) {
            String label = visit.getDiagnosis() == null ? "" : visit.getDiagnosis().trim().replaceAll("\\s+", " ");
            if (label.isEmpty()) continue;
            String key = label.toLowerCase(Locale.ROOT);
            labels.putIfAbsent(key, label);
            counts.merge(key, 1L, Long::sum);
        }
        return counts.entrySet().stream()
                .map(entry -> new AnalyticsDashboardResponse.DiagnosisCount(labels.get(entry.getKey()), entry.getValue()))
                .sorted(Comparator.comparingLong(AnalyticsDashboardResponse.DiagnosisCount::count).reversed()
                        .thenComparing(AnalyticsDashboardResponse.DiagnosisCount::diagnosis))
                .limit(TOP_DIAGNOSES).toList();
    }
}
