package com.careLink.backend.service;

import com.careLink.backend.dto.AppointmentSlotRequest;
import com.careLink.backend.dto.AppointmentSlotResponse;
import com.careLink.backend.dto.SlotBatchRequest;
import com.careLink.backend.dto.SlotBatchResponse;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.AppointmentSlotRepository;
import com.careLink.backend.repository.ClinicStaffRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentSlotService {
    private static final int SINGLE_PATIENT_CAPACITY = 1;
    /** Slots last 20 minutes and start on the hour or half hour; one doctor's slots are at least 10 minutes apart. */
    static final int SLOT_MINUTES = 20;
    static final int GRID_MINUTES = 30;
    static final int DOCTOR_BUFFER_MINUTES = 10;
    private static final DateTimeFormatter BATCH_DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    private static final UUID CREATE_SENTINEL = new UUID(0L, 0L);
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    private final AppointmentSlotRepository slots;
    private final ClinicStaffRepository staff;
    private final ClinicAccessService access;
    private final ClinicScheduleService schedule;
    private final AppointmentRepository appointments;

    @org.springframework.beans.factory.annotation.Autowired
    public AppointmentSlotService(AppointmentSlotRepository slots, ClinicStaffRepository staff, ClinicAccessService access,
                                  ClinicScheduleService schedule, AppointmentRepository appointments) {
        this.slots = slots;
        this.staff = staff;
        this.access = access;
        this.schedule = schedule;
        this.appointments = appointments;
    }

    /** Without the appointment repository, slots are only checked against other slots. */
    public AppointmentSlotService(AppointmentSlotRepository slots, ClinicStaffRepository staff, ClinicAccessService access,
                                  ClinicScheduleService schedule) {
        this(slots, staff, access, schedule, null);
    }

    @Transactional(readOnly = true)
    public List<AppointmentSlotResponse> list(ClinicPrincipal principal, LocalDate from, LocalDate to) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        if (from == null || to == null || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 93)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid slot date range of up to 93 days.");
        return slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), from, to)
                .stream().map(AppointmentSlotResponse::from).toList();
    }

    @Transactional
    public AppointmentSlotResponse create(ClinicPrincipal principal, AppointmentSlotRequest request) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        ClinicStaff doctor = resolveDoctor(request, clinic.getId());
        validate(request, clinic, CREATE_SENTINEL, doctor.getUser().getFullName());
        return AppointmentSlotResponse.from(slots.save(new AppointmentSlot(clinic, doctor, request.date(), request.startTime(),
                request.endTime(), doctor.getUser().getFullName(), SINGLE_PATIENT_CAPACITY,
                request.appointmentType(), request.available())));
    }

    /**
     * Repeats each slot on every day from {@code from} to {@code to}, within one month. A day the clinic is closed,
     * a slot outside that day's hours or during lunch, a time already past, and a time too close to the doctor's
     * other slots are skipped and reported. Everything else is created together.
     */
    @Transactional
    public SlotBatchResponse createBatch(ClinicPrincipal principal, SlotBatchRequest request) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        LocalDateTime now = LocalDateTime.now(CLINIC_ZONE);
        if (request.to().isBefore(request.from()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "The end date must be on or after the start date.");
        if (!YearMonth.from(request.from()).equals(YearMonth.from(request.to())))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose dates within one month, for example 1 to 31 December.");
        requireEditableDate(request.from());

        Map<UUID, ClinicStaff> doctors = new LinkedHashMap<>();
        List<SlotBatchRequest.Entry> entries = request.slots();
        for (int i = 0; i < entries.size(); i++) {
            SlotBatchRequest.Entry entry = entries.get(i);
            requireGridStart(entry.startTime());
            ClinicStaff doctor = doctors.computeIfAbsent(entry.doctorId(), id -> resolveDoctor(id, clinic.getId()));
            for (int j = 0; j < i; j++) {
                SlotBatchRequest.Entry other = entries.get(j);
                if (other.doctorId().equals(entry.doctorId()) && other.startTime().equals(entry.startTime()))
                    throw new ApiException(HttpStatus.BAD_REQUEST, doctor.getUser().getFullName() + " has the "
                            + entry.startTime() + " slot twice. Remove one of them.");
            }
        }

        Map<LocalDate, List<AppointmentSlot>> existing = new LinkedHashMap<>();
        slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), request.from(), request.to())
                .forEach(slot -> existing.computeIfAbsent(slot.getDate(), date -> new ArrayList<>()).add(slot));
        List<Appointment> visits = occupying(clinic.getId(), request.from(), request.to());
        List<AppointmentSlot> created = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        int skippedCount = 0;
        for (var day : schedule.hoursBetween(clinic, request.from(), request.to()).entrySet()) {
            LocalDate date = day.getKey();
            if (day.getValue().hours().isEmpty()) {
                skippedCount += entries.size();
                String note = day.getValue().note();
                skipped.add(BATCH_DATE.format(date) + ": clinic closed" + (note == null ? "" : " (" + note + ")"));
                continue;
            }
            ClinicHours.TimeRange hours = day.getValue().hours().get();
            List<AppointmentSlot> sameDay = existing.computeIfAbsent(date, value -> new ArrayList<>());
            for (SlotBatchRequest.Entry entry : entries) {
                ClinicStaff doctor = doctors.get(entry.doctorId());
                String name = doctor.getUser().getFullName();
                LocalTime start = entry.startTime(), end = start.plusMinutes(SLOT_MINUTES);
                String reason = !LocalDateTime.of(date, start).isAfter(now) ? "time has passed"
                        : hours.overlapsBreak(start, end) ? "during the lunch break " + hours.breakStart() + "–" + hours.breakEnd()
                        : !hours.contains(start, end) ? "outside opening hours " + hours.start() + "–" + hours.end()
                        : sameDay.stream().anyMatch(slot -> name.equals(slot.getDoctorName())
                                && slot.getStartTime().isBefore(end.plusMinutes(DOCTOR_BUFFER_MINUTES))
                                && slot.getEndTime().isAfter(start.minusMinutes(DOCTOR_BUFFER_MINUTES)))
                            ? "already has a slot within 10 minutes"
                        : clashesWithVisit(visits, date, name, start, end, null) ? "already has a patient within 10 minutes" : null;
                if (reason != null) {
                    skippedCount++;
                    skipped.add(BATCH_DATE.format(date) + " " + start + ", " + name + ": " + reason);
                    continue;
                }
                AppointmentSlot slot = new AppointmentSlot(clinic, doctor, date, start, end, name, SINGLE_PATIENT_CAPACITY,
                        entry.appointmentType().trim(), true);
                created.add(slot);
                sameDay.add(slot);
            }
        }
        slots.saveAll(created);
        return new SlotBatchResponse(created.size(), skippedCount, skipped);
    }

    @Transactional
    public AppointmentSlotResponse update(ClinicPrincipal principal, UUID slotId, AppointmentSlotRequest request) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        AppointmentSlot slot = findOwned(slotId, clinic.getId());
        requireEditableDate(slot.getDate());
        ClinicStaff doctor = resolveDoctor(request, clinic.getId());
        validate(request, clinic, slotId, doctor.getUser().getFullName());
        slot.update(doctor, request.date(), request.startTime(), request.endTime(), doctor.getUser().getFullName(), slot.getCapacity(),
                request.appointmentType(), request.available());
        return AppointmentSlotResponse.from(slot);
    }

    @Transactional
    public void delete(ClinicPrincipal principal, UUID slotId) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        AppointmentSlot slot = findOwned(slotId, clinic.getId());
        requireEditableDate(slot.getDate());
        if (slot.getBookedCount() > 0)
            throw new ApiException(HttpStatus.CONFLICT, "This slot has bookings and cannot be deleted. Mark it unavailable instead.");
        slots.delete(slot);
    }

    private void validate(AppointmentSlotRequest request, Clinic clinic, UUID excludedId, String doctorName) {
        requireEditableDate(request.date());
        requireGridStart(request.startTime());
        LocalDateTime now = LocalDateTime.now(CLINIC_ZONE);
        if (!LocalDateTime.of(request.date(), request.startTime()).isAfter(now))
            throw new ApiException(HttpStatus.BAD_REQUEST, "That time has already passed. Choose a start time later than "
                    + now.toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH)) + ".");
        if (!request.endTime().isAfter(request.startTime())
                || Duration.between(request.startTime(), request.endTime()).toMinutes() != SLOT_MINUTES)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Each appointment slot lasts 20 minutes, for example 9:00–9:20.");
        schedule.requireAllows(clinic, request.date(), request.startTime(), request.endTime());
        if (slots.hasOverlap(clinic.getId(), request.date(), doctorName,
                request.startTime().minusMinutes(DOCTOR_BUFFER_MINUTES),
                request.endTime().plusMinutes(DOCTOR_BUFFER_MINUTES), excludedId))
            throw new ApiException(HttpStatus.CONFLICT,
                    "Keep a 10-minute buffer between this doctor's appointment slots.");
        // A walk-in takes the doctor's time without a slot, so a new slot must keep clear of it too.
        if (clashesWithVisit(occupying(clinic.getId(), request.date(), request.date()), request.date(), doctorName,
                request.startTime(), request.endTime(), excludedId))
            throw new ApiException(HttpStatus.CONFLICT, "Keep a 10-minute buffer: " + doctorName
                    + " already has a patient (such as a walk-in) close to this time.");
    }

    private List<Appointment> occupying(UUID clinicId, LocalDate from, LocalDate to) {
        return appointments == null ? List.of() : appointments.findOccupyingBetween(clinicId, from, to);
    }

    /**
     * True when the doctor has a patient within the 10-minute buffer of this time. A visit booked into the slot being
     * edited is that slot's own booking, not a clash.
     */
    static boolean clashesWithVisit(List<Appointment> visits, LocalDate date, String doctorName, LocalTime start, LocalTime end,
                                    UUID editedSlotId) {
        return visits.stream().anyMatch(visit -> visit.getDate().equals(date)
                && visit.getDoctorName() != null && visit.getDoctorName().equalsIgnoreCase(doctorName)
                && (editedSlotId == null || visit.getSlot() == null || !editedSlotId.equals(visit.getSlot().getId()))
                && visit.getStartTime().isBefore(end.plusMinutes(DOCTOR_BUFFER_MINUTES))
                && visit.getEndTime().isAfter(start.minusMinutes(DOCTOR_BUFFER_MINUTES)));
    }

    private static void requireGridStart(LocalTime start) {
        if (start.getMinute() % GRID_MINUTES != 0 || start.getSecond() != 0 || start.getNano() != 0)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Slots start on the hour or half hour, for example 9:00 or 9:30.");
    }

    private void requireEditableDate(LocalDate date) {
        if (date.isBefore(LocalDate.now(CLINIC_ZONE)))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Past appointment slots are read-only. Choose today or a future date.");
    }

    private ClinicStaff resolveDoctor(AppointmentSlotRequest request, UUID clinicId) {
        if (request.doctorId() == null)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select a registered doctor account.");
        return resolveDoctor(request.doctorId(), clinicId);
    }

    private ClinicStaff resolveDoctor(UUID doctorId, UUID clinicId) {
        return staff.findByIdAndClinicIdAndStaffRole(doctorId, clinicId, "DOCTOR")
                .filter(member -> member.getUser().isActive())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Select an active doctor from this clinic."));
    }

    private AppointmentSlot findOwned(UUID slotId, UUID clinicId) {
        return slots.findByIdAndClinicId(slotId, clinicId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Appointment slot was not found."));
    }

}
