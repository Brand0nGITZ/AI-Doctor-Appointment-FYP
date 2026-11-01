package com.careLink.backend.service;

import com.careLink.backend.dto.AppointmentSlotRequest;
import com.careLink.backend.dto.AppointmentSlotResponse;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentSlotRepository;
import com.careLink.backend.repository.ClinicStaffRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentSlotService {
    private static final int SINGLE_PATIENT_CAPACITY = 1;
    private static final int DOCTOR_BUFFER_MINUTES = 15;
    private static final UUID CREATE_SENTINEL = new UUID(0L, 0L);
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    private final AppointmentSlotRepository slots;
    private final ClinicStaffRepository staff;
    private final ClinicAccessService access;
    private final ClinicScheduleService schedule;

    public AppointmentSlotService(AppointmentSlotRepository slots, ClinicStaffRepository staff, ClinicAccessService access,
                                  ClinicScheduleService schedule) {
        this.slots = slots;
        this.staff = staff;
        this.access = access;
        this.schedule = schedule;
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
        if (!request.endTime().isAfter(request.startTime()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "End time must be later than start time.");
        if (Duration.between(request.startTime(), request.endTime()).toMinutes() > 30)
            throw new ApiException(HttpStatus.BAD_REQUEST, "An appointment slot cannot be longer than 30 minutes.");
        schedule.requireAllows(clinic, request.date(), request.startTime(), request.endTime());
        if (slots.hasOverlap(clinic.getId(), request.date(), doctorName,
                request.startTime().minusMinutes(DOCTOR_BUFFER_MINUTES),
                request.endTime().plusMinutes(DOCTOR_BUFFER_MINUTES), excludedId))
            throw new ApiException(HttpStatus.CONFLICT,
                    "Keep a 15-minute buffer between this doctor's appointment slots.");
    }

    private void requireEditableDate(LocalDate date) {
        if (date.isBefore(LocalDate.now(CLINIC_ZONE)))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Past appointment slots are read-only. Choose today or a future date.");
    }

    private ClinicStaff resolveDoctor(AppointmentSlotRequest request, UUID clinicId) {
        if (request.doctorId() == null)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select a registered doctor account.");
        return staff.findByIdAndClinicIdAndStaffRole(request.doctorId(), clinicId, "DOCTOR")
                .filter(member -> member.getUser().isActive())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Select an active doctor from this clinic."));
    }

    private AppointmentSlot findOwned(UUID slotId, UUID clinicId) {
        return slots.findByIdAndClinicId(slotId, clinicId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Appointment slot was not found."));
    }

}
