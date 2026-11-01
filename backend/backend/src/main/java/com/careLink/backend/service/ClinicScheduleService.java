package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClinicScheduleService {
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    private final ClinicScheduleExceptionRepository exceptions;
    private final AppointmentSlotRepository slots;
    private final ClinicAccessService access;

    public ClinicScheduleService(ClinicScheduleExceptionRepository exceptions, AppointmentSlotRepository slots,
                                 ClinicAccessService access) {
        this.exceptions = exceptions; this.slots = slots; this.access = access;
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
        if (date.isBefore(LocalDate.now(CLINIC_ZONE))) throw new ApiException(HttpStatus.BAD_REQUEST, "Past schedules are read-only.");
        if (request.open() && (request.startTime() == null || request.endTime() == null || !request.endTime().isAfter(request.startTime())))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose valid opening and closing times.");
        List<AppointmentSlot> daySlots = slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), date, date);
        List<AppointmentSlot> booked = daySlots.stream().filter(slot -> slot.getBookedCount() > 0).toList();
        if (!request.open() && !booked.isEmpty())
            throw new ApiException(HttpStatus.CONFLICT, "This clinic cannot close on that date because " + booked.size()
                    + " booked appointment slot" + (booked.size() == 1 ? " exists." : "s exist."));
        if (request.open() && booked.stream().anyMatch(slot -> slot.getStartTime().isBefore(request.startTime())
                || slot.getEndTime().isAfter(request.endTime())))
            throw new ApiException(HttpStatus.CONFLICT, "The new hours exclude one or more booked slots. Keep hours that include every booking.");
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

    @Transactional(readOnly = true)
    public boolean allows(AppointmentSlot slot) {
        return hours(slot.getClinic(), slot.getDate()).map(range -> range.contains(slot.getStartTime(), slot.getEndTime())).orElse(false);
    }

    @Transactional(readOnly = true)
    public void requireAllows(Clinic clinic, LocalDate date, LocalTime start, LocalTime end) {
        Optional<ClinicHours.TimeRange> hours = hours(clinic, date);
        if (hours.isEmpty()) throw new ApiException(HttpStatus.CONFLICT, "The clinic is closed on the selected date.");
        if (!hours.get().contains(start, end)) throw new ApiException(HttpStatus.CONFLICT,
                "Choose a time within clinic operating hours: " + hours.get().start() + "–" + hours.get().end() + ".");
    }
}
