package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClinicScheduleService {
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    private final ClinicScheduleExceptionRepository exceptions;
    private final AppointmentSlotRepository slots;
    private final ClinicAccessService access;
    private final Clock clock;

    @Autowired
    public ClinicScheduleService(ClinicScheduleExceptionRepository exceptions, AppointmentSlotRepository slots,
                                 ClinicAccessService access) {
        this(exceptions, slots, access, Clock.system(CLINIC_ZONE));
    }

    ClinicScheduleService(ClinicScheduleExceptionRepository exceptions, AppointmentSlotRepository slots,
                          ClinicAccessService access, Clock clock) {
        this.exceptions = exceptions; this.slots = slots; this.access = access; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ClinicScheduleExceptionResponse> list(ClinicPrincipal principal, LocalDate from, LocalDate to) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        if (from == null || to == null || to.isBefore(from)) throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid date range.");
        return exceptions.findByClinicIdAndDateBetweenOrderByDateAsc(clinic.getId(), from, to).stream()
                .map(ClinicScheduleExceptionResponse::from).toList();
    }

    @Transactional
    public ClinicScheduleExceptionResponse save(ClinicPrincipal principal, LocalDate date,
                                                ClinicScheduleExceptionRequest request) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        LocalDateTime now = LocalDateTime.now(clock);
        if (date.isBefore(now.toLocalDate())) throw new ApiException(HttpStatus.BAD_REQUEST, "Past schedules are read-only.");
        ClinicHours.TimeRange newHours = validHours(request.open(), request.startTime(), request.endTime(),
                request.breakStart(), request.breakEnd());
        List<AppointmentSlot> daySlots = slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), date, date);
        // Appointments that have already finished today cannot be affected by new hours.
        List<AppointmentSlot> booked = daySlots.stream()
                .filter(slot -> slot.getBookedCount() > 0 && LocalDateTime.of(date, slot.getEndTime()).isAfter(now))
                .toList();
        if (!request.open() && !booked.isEmpty())
            throw new ApiException(HttpStatus.CONFLICT, "This clinic cannot close on that date because " + booked.size()
                    + " booked appointment slot" + (booked.size() == 1 ? " exists." : "s exist."));
        if (request.open()) {
            List<String> excluded = booked.stream()
                    .filter(slot -> !newHours.contains(slot.getStartTime(), slot.getEndTime()))
                    .map(slot -> slot.getStartTime() + "–" + slot.getEndTime()).toList();
            if (!excluded.isEmpty()) throw new ApiException(HttpStatus.CONFLICT, "The new hours exclude booked appointment"
                    + (excluded.size() == 1 ? " " : "s ") + String.join(", ", excluded) + ". Keep hours that include every upcoming booking.");
        }
        // Unbooked slots that no longer fit could never be booked, so they are removed rather than left on the calendar.
        List<AppointmentSlot> unused = daySlots.stream()
                .filter(slot -> slot.getBookedCount() == 0 && LocalDateTime.of(date, slot.getEndTime()).isAfter(now))
                .filter(slot -> newHours == null || !newHours.contains(slot.getStartTime(), slot.getEndTime()))
                .toList();
        ClinicScheduleException value = exceptions.findByClinicIdAndDate(clinic.getId(), date)
                .orElseGet(() -> new ClinicScheduleException(clinic, date, request.open(), request.startTime(), request.endTime(), request.note()));
        value.update(request.open(), request.startTime(), request.endTime(), request.breakStart(), request.breakEnd(), request.note());
        slots.deleteAll(unused);
        return ClinicScheduleExceptionResponse.from(exceptions.save(value)).withSlotsRemoved(unused.size());
    }

    /**
     * Checks hours for a special date or date range. Returns null for a closed day.
     * A lunch break is optional, but needs both times and must sit strictly inside the opening hours.
     */
    static ClinicHours.TimeRange validHours(boolean open, LocalTime start, LocalTime end, LocalTime breakStart, LocalTime breakEnd) {
        if (!open) return null;
        if (start == null || end == null || !end.isAfter(start))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose valid opening and closing times.");
        if ((breakStart == null) != (breakEnd == null))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter both the start and end of the lunch break.");
        if (breakStart != null && (!breakEnd.isAfter(breakStart) || !breakStart.isAfter(start) || !breakEnd.isBefore(end)))
            throw new ApiException(HttpStatus.BAD_REQUEST, "The lunch break must start after opening and end before closing.");
        String length = breakStart == null ? null : ClinicHours.lunchLengthProblem(breakStart, breakEnd);
        if (length != null) throw new ApiException(HttpStatus.BAD_REQUEST, "The lunch break " + length);
        return new ClinicHours.TimeRange(start, end, breakStart, breakEnd);
    }

    /**
     * Saves the clinic profile, refusing new weekly hours or lunch breaks that would leave an upcoming booking
     * outside opening hours. Unbooked upcoming slots that no longer fit are removed, since patients could never book
     * them. Dates with special hours keep those hours, so they are not checked.
     */
    @Transactional
    public ClinicProfileResponse updateProfile(ClinicPrincipal principal, ClinicProfileUpdateRequest request) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        String breakHours = request.breakHours() == null || request.breakHours().isBlank() ? null : request.breakHours().trim();
        String problem = ClinicHours.breakProblem(request.operatingHours(), breakHours);
        if (problem != null) throw new ApiException(HttpStatus.BAD_REQUEST, problem);
        LocalDateTime now = LocalDateTime.now(clock);
        Set<LocalDate> specialDates = exceptions.findByClinicIdAndDateBetweenOrderByDateAsc(clinic.getId(), now.toLocalDate(),
                now.toLocalDate().plusYears(2)).stream().map(ClinicScheduleException::getDate).collect(Collectors.toSet());
        List<AppointmentSlot> outside = slots.findByClinicIdAndDateGreaterThanEqual(clinic.getId(), now.toLocalDate())
                .stream()
                .filter(slot -> LocalDateTime.of(slot.getDate(), slot.getEndTime()).isAfter(now) && !specialDates.contains(slot.getDate()))
                .filter(slot -> !ClinicHours.weekly(request.operatingHours(), breakHours, slot.getDate().getDayOfWeek())
                        .map(hours -> hours.contains(slot.getStartTime(), slot.getEndTime())).orElse(false))
                .sorted(Comparator.comparing(AppointmentSlot::getDate).thenComparing(AppointmentSlot::getStartTime))
                .toList();
        List<String> clashes = outside.stream().filter(slot -> slot.getBookedCount() > 0).map(ClinicScheduleService::describe).toList();
        if (!clashes.isEmpty()) throw new ApiException(HttpStatus.CONFLICT, "Nothing was saved. These upcoming bookings fall outside the new hours: "
                + summary(clashes) + ". Move or cancel them first, or keep hours that include them.");
        List<AppointmentSlot> unused = outside.stream().filter(slot -> slot.getBookedCount() == 0).toList();
        slots.deleteAll(unused);
        clinic.updateBreakHours(breakHours);
        return access.updateProfile(principal, request).withSlotsRemoved(unused.size());
    }

    /** A booked slot as staff would recognise it, e.g. "Mon 9 Nov 13:00–13:30 (Dr Tan)". */
    static String describe(AppointmentSlot slot) {
        return slot.getDate().format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)) + " "
                + slot.getStartTime() + "–" + slot.getEndTime() + " (" + slot.getDoctorName() + ")";
    }

    /** The first five items, then a count of the rest, so an error message stays readable. */
    static String summary(List<String> items) {
        return items.size() <= 5 ? String.join(", ", items)
                : String.join(", ", items.subList(0, 5)) + " and " + (items.size() - 5) + " more";
    }

    @Transactional
    public void delete(ClinicPrincipal principal, LocalDate date) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        exceptions.findByClinicIdAndDate(clinic.getId(), date).ifPresent(exceptions::delete);
    }

    @Transactional(readOnly = true)
    public Optional<ClinicHours.TimeRange> hours(Clinic clinic, LocalDate date) {
        return ClinicHours.resolve(clinic, date, exceptions.findByClinicIdAndDate(clinic.getId(), date).orElse(null));
    }

    /** The hours and any special-date note for every date in a range, reading special dates once. Empty hours mean closed. */
    @Transactional(readOnly = true)
    public Map<LocalDate, DayHours> hoursBetween(Clinic clinic, LocalDate from, LocalDate to) {
        Map<LocalDate, ClinicScheduleException> special = exceptions.findByClinicIdAndDateBetweenOrderByDateAsc(clinic.getId(), from, to)
                .stream().collect(Collectors.toMap(ClinicScheduleException::getDate, value -> value));
        Map<LocalDate, DayHours> result = new LinkedHashMap<>();
        from.datesUntil(to.plusDays(1)).forEach(date -> result.put(date, new DayHours(
                ClinicHours.resolve(clinic, date, special.get(date)),
                Optional.ofNullable(special.get(date)).map(ClinicScheduleException::getNote).orElse(null))));
        return result;
    }

    public record DayHours(Optional<ClinicHours.TimeRange> hours, String note) {}

    /** Keeps the slots inside clinic hours. Special hours are read once for the whole range, not once per slot. */
    @Transactional(readOnly = true)
    public List<AppointmentSlot> allowed(List<AppointmentSlot> candidates, LocalDate from, LocalDate to) {
        if (candidates.isEmpty()) return candidates;
        Set<UUID> clinicIds = candidates.stream().map(slot -> slot.getClinic().getId()).collect(Collectors.toSet());
        Map<ClinicDate, ClinicScheduleException> special = exceptions.findByClinicIdInAndDateBetween(clinicIds, from, to).stream()
                .collect(Collectors.toMap(value -> new ClinicDate(value.getClinic().getId(), value.getDate()), value -> value));
        return candidates.stream().filter(slot -> ClinicHours
                        .resolve(slot.getClinic(), slot.getDate(), special.get(new ClinicDate(slot.getClinic().getId(), slot.getDate())))
                        .map(range -> range.contains(slot.getStartTime(), slot.getEndTime())).orElse(false))
                .toList();
    }

    @Transactional(readOnly = true)
    public void requireAllows(Clinic clinic, LocalDate date, LocalTime start, LocalTime end) {
        Optional<ClinicHours.TimeRange> hours = hours(clinic, date);
        if (hours.isEmpty()) throw new ApiException(HttpStatus.CONFLICT, "The clinic is closed on the selected date.");
        if (hours.get().overlapsBreak(start, end)) throw new ApiException(HttpStatus.CONFLICT,
                "That time is during the clinic's lunch break (" + hours.get().breakStart() + "–" + hours.get().breakEnd() + ").");
        if (!hours.get().contains(start, end)) throw new ApiException(HttpStatus.CONFLICT,
                "Choose a time within clinic operating hours: " + hours.get().label() + ".");
    }

    private record ClinicDate(UUID clinicId, LocalDate date) {}
}
