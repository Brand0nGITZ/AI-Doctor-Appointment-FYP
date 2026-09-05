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
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentSlotService {
    private static final UUID CREATE_SENTINEL = new UUID(0L, 0L);
    private static final Set<String> PROTOTYPE_DOCTORS = Set.of(
            "Dr. Aisha Rahman", "Dr. Daniel Lee", "Dr. Nur Izzati");
    private final AppointmentSlotRepository slots;
    private final ClinicStaffRepository staff;

    public AppointmentSlotService(AppointmentSlotRepository slots, ClinicStaffRepository staff) {
        this.slots = slots;
        this.staff = staff;
    }

    @Transactional(readOnly = true)
    public List<AppointmentSlotResponse> list(ClinicPrincipal principal, LocalDate from, LocalDate to) {
        Clinic clinic = verifiedClinic(principal);
        if (from == null || to == null || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 93)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid slot date range of up to 93 days.");
        return slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), from, to)
                .stream().map(AppointmentSlotResponse::from).toList();
    }

    @Transactional
    public AppointmentSlotResponse create(ClinicPrincipal principal, AppointmentSlotRequest request) {
        Clinic clinic = verifiedClinic(principal);
        validate(request, clinic.getId(), CREATE_SENTINEL, 0);
        return AppointmentSlotResponse.from(slots.save(new AppointmentSlot(clinic, request.date(), request.startTime(),
                request.endTime(), request.doctorName(), request.capacity(), request.appointmentType(), request.available())));
    }

    @Transactional
    public AppointmentSlotResponse update(ClinicPrincipal principal, UUID slotId, AppointmentSlotRequest request) {
        Clinic clinic = verifiedClinic(principal);
        AppointmentSlot slot = findOwned(slotId, clinic.getId());
        validate(request, clinic.getId(), slotId, slot.getBookedCount());
        slot.update(request.date(), request.startTime(), request.endTime(), request.doctorName(), request.capacity(),
                request.appointmentType(), request.available());
        return AppointmentSlotResponse.from(slot);
    }

    @Transactional
    public void delete(ClinicPrincipal principal, UUID slotId) {
        Clinic clinic = verifiedClinic(principal);
        AppointmentSlot slot = findOwned(slotId, clinic.getId());
        if (slot.getBookedCount() > 0)
            throw new ApiException(HttpStatus.CONFLICT, "This slot has bookings and cannot be deleted. Mark it unavailable instead.");
        slots.delete(slot);
    }

    private void validate(AppointmentSlotRequest request, UUID clinicId, UUID excludedId, int bookedCount) {
        if (!request.endTime().isAfter(request.startTime()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "End time must be later than start time.");
        if (Duration.between(request.startTime(), request.endTime()).toMinutes() > 30)
            throw new ApiException(HttpStatus.BAD_REQUEST, "An appointment slot cannot be longer than 30 minutes.");
        if (!PROTOTYPE_DOCTORS.contains(request.doctorName().trim()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select a doctor from the available doctor list.");
        if (request.capacity() < bookedCount)
            throw new ApiException(HttpStatus.CONFLICT, "Capacity cannot be lower than the number of existing bookings.");
        if (slots.hasOverlap(clinicId, request.date(), request.doctorName().trim(), request.startTime(), request.endTime(), excludedId))
            throw new ApiException(HttpStatus.CONFLICT, "This doctor already has an overlapping slot on the selected date.");
    }

    private AppointmentSlot findOwned(UUID slotId, UUID clinicId) {
        return slots.findByIdAndClinicId(slotId, clinicId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Appointment slot was not found."));
    }

    private Clinic verifiedClinic(ClinicPrincipal principal) {
        ClinicStaff membership = staff.findByUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No clinic registration exists for this account."));
        Clinic clinic = membership.getClinic();
        if (!membership.getUser().isActive() || !clinic.isActive())
            throw new ApiException(HttpStatus.FORBIDDEN, "This clinic account is disabled.");
        if (clinic.getVerificationStatus() != VerificationStatus.VERIFIED)
            throw new ApiException(HttpStatus.FORBIDDEN, "Clinic verification is required before managing appointment slots.");
        return clinic;
    }
}
