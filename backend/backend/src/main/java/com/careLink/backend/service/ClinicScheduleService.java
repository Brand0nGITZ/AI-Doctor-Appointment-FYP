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
        if (request.open() && (request.startTime() == null || request.endTime() == null || !request.endTime().isAfter(request.startTime())))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose valid opening and closing times.");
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
                    .filter(slot -> slot.getStartTime().isBefore(request.startTime()) || slot.getEndTime().isAfter(request.endTime()))
                    .map(slot -> slot.getStartTime() + "–" + slot.getEndTime()).toList();
            if (!excluded.isEmpty()) throw new ApiException(HttpStatus.CONFLICT, "The new hours exclude booked appointment"
                    + (excluded.size() == 1 ? " " : "s ") + String.join(", ", excluded) + ". Keep hours that include every upcoming booking.");
        }
        ClinicScheduleException value = exceptions.findByClinicIdAndDate(clinic.getId(), date)
                .orElseGet(() -> new ClinicScheduleException(clinic, date, request.open(), request.startTime(), request.endTime(), request.note()));
        value.update(request.open(), request.startTime(), request.endTime(), request.note());
        return ClinicScheduleExceptionResponse.from(exceptions.save(value));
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
        if (!hours.get().contains(start, end)) throw new ApiException(HttpStatus.CONFLICT,
                "Choose a time within clinic operating hours: " + hours.get().start() + "–" + hours.get().end() + ".");
    }

    private record ClinicDate(UUID clinicId, LocalDate date) {}
}
