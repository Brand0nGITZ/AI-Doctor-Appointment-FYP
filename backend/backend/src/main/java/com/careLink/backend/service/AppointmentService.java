package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppointmentService {
    public static final List<String> DOCTORS = List.of("Dr. Aisha Rahman", "Dr. Daniel Lee", "Dr. Nur Izzati");
    /** Walk-ins take a slot the clinic created that no one has booked, so they follow the same 20-minute slot rules. */
    private static final int WALK_IN_MINUTES = AppointmentSlotService.SLOT_MINUTES;
    private static final int BUFFER_MINUTES = AppointmentSlotService.DOCTOR_BUFFER_MINUTES;
    /** A clinic may cancel an online booking only up to this long before it starts. */
    static final Duration CLINIC_CANCEL_NOTICE = Duration.ofHours(1);
    public static final List<String> CANCELLATION_REASONS = List.of("Doctor unavailable", "Clinic emergency closure",
            "Staff meeting or training", "Equipment or facility problem", "Schedule change", "Other");
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    private static final java.time.format.DateTimeFormatter CUTOFF_TIME =
            java.time.format.DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private final AppointmentRepository appointments;
    private final AppointmentSlotRepository slots;
    private final ClinicPatientRepository patients;
    private final PatientRecordRepository patientRecords;
    private final ClinicStaffRepository staff;
    private final ApplicationEventPublisher events;

    public AppointmentService(AppointmentRepository appointments, AppointmentSlotRepository slots,
                              ClinicPatientRepository patients, PatientRecordRepository patientRecords,
                              ClinicStaffRepository staff, ApplicationEventPublisher events) {
        this.appointments = appointments; this.slots = slots; this.patients = patients;
        this.patientRecords = patientRecords; this.staff = staff; this.events = events;
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> list(ClinicPrincipal principal, LocalDate from, LocalDate to) {
        Clinic clinic = verifiedClinic(principal);
        if (from == null || to == null || to.isBefore(from) || Duration.between(from.atStartOfDay(), to.plusDays(1).atStartOfDay()).toDays() > 94)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid appointment date range of up to 93 days.");
        return appointments.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), from, to)
                .stream().map(AppointmentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public WalkInOptionsResponse options(ClinicPrincipal principal, LocalDate date, LocalTime arrivalTime) {
        Clinic clinic = verifiedClinic(principal);
        List<AppointmentSlot> daySlots = slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), date, date);
        List<ClinicStaff> registeredDoctors = staff.findByClinicIdAndStaffRoleOrderByUserFullNameAsc(clinic.getId(), "DOCTOR")
                .stream().filter(member -> member.getUser().isActive()).toList();
        List<String> doctorNames = registeredDoctors.isEmpty() ? DOCTORS
                : registeredDoctors.stream().map(member -> member.getUser().getFullName()).toList();
        List<WalkInOptionsResponse.DoctorOption> doctorOptions = doctorNames.stream().map(doctor -> {
            // Only created slots that are still open, not booked, and not over by the time the patient arrives.
            List<WalkInOptionsResponse.AvailableTime> times = daySlots.stream()
                    .filter(slot -> slot.getDoctorName().equals(doctor) && openForWalkIn(slot, arrivalTime))
                    .filter(slot -> !doctorBusy(clinic.getId(), date, doctor, slot.getStartTime(), slot.getEndTime()))
                    .sorted(Comparator.comparing(AppointmentSlot::getStartTime))
                    .map(slot -> new WalkInOptionsResponse.AvailableTime(slot.getId(), slot.getStartTime(), slot.getEndTime()))
                    .toList();
            return new WalkInOptionsResponse.DoctorOption(doctor, !times.isEmpty(), times);
        }).sorted(Comparator.comparing(WalkInOptionsResponse.DoctorOption::available).reversed()
                .thenComparing(option -> option.availableTimes().isEmpty() ? LocalTime.MAX : option.availableTimes().get(0).startTime()))
                .toList();
        return new WalkInOptionsResponse(date, arrivalTime, WALK_IN_MINUTES, doctorOptions);
    }

    @Transactional
    public AppointmentResponse registerWalkIn(ClinicPrincipal principal, WalkInRequest request) {
        Clinic clinic = verifiedClinic(principal);
        List<ClinicStaff> registeredDoctors = staff.findByClinicIdAndStaffRoleOrderByUserFullNameAsc(clinic.getId(), "DOCTOR")
                .stream().filter(member -> member.getUser().isActive()).toList();
        ClinicStaff doctorStaff = registeredDoctors.stream()
                .filter(member -> member.getUser().getFullName().equalsIgnoreCase(request.doctorName().trim()))
                .findFirst().orElse(null);
        if (doctorStaff == null && (!registeredDoctors.isEmpty() || !DOCTORS.contains(request.doctorName().trim())))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select a doctor from the available doctor list.");
        if (request.slotId() == null)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose one of the clinic's open appointment slots for this walk-in.");
        AppointmentSlot slot = slots.findByIdAndClinicId(request.slotId(), clinic.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "The selected appointment slot was not found."));
        if (!openForWalkIn(slot, request.arrivalTime())
                || !slot.getDate().equals(request.appointmentDate())
                || !slot.getDoctorName().equals(request.doctorName().trim())
                || !slot.getStartTime().equals(request.startTime()))
            throw new ApiException(HttpStatus.CONFLICT, "That slot is no longer available. Choose another option.");
        if (slot.getDoctorStaff() != null) doctorStaff = slot.getDoctorStaff();
        LocalTime endTime = slot.getEndTime();
        if (doctorBusy(clinic.getId(), request.appointmentDate(), request.doctorName().trim(), request.startTime(), endTime))
            throw new ApiException(HttpStatus.CONFLICT, "That doctor already has a patient at the selected time.");

        PatientRecord patientRecord = patientRecords.findByIcNumber(request.icNumber().trim())
                .orElseGet(() -> new PatientRecord(request.icNumber(), request.dateOfBirth(), request.gender(),
                        request.emergencyContact(), request.knownAllergies()));
        patientRecord.update(request.dateOfBirth(), request.gender(), request.emergencyContact(), request.knownAllergies());
        patientRecord = patientRecords.save(patientRecord);

        ClinicPatient patient = patients.findByClinicIdAndIcNumber(clinic.getId(), request.icNumber().trim())
                .orElseGet(() -> new ClinicPatient(clinic, nextReference(), request.fullName(), request.phone(), request.icNumber(),
                        request.dateOfBirth(), request.gender(), request.emergencyContact(), request.knownAllergies()));
        patient.update(request.fullName(), request.phone(), request.icNumber(), request.dateOfBirth(), request.gender(),
                request.emergencyContact(), request.knownAllergies());
        patient.linkPatientRecord(patientRecord);
        patient = patients.save(patient);
        if (appointments.hasPatientOverlap(clinic.getId(), patient.getId(), request.appointmentDate(), request.startTime(), endTime))
            throw new ApiException(HttpStatus.CONFLICT, "This patient already has an appointment during the selected time.");
        int queueNumber = appointments.maxQueueNumber(clinic.getId(), request.appointmentDate()) + 1;
        Instant arrival = ZonedDateTime.of(request.appointmentDate(), request.arrivalTime(), ZoneId.of("Asia/Kuala_Lumpur")).toInstant();
        Appointment appointment = new Appointment(clinic, patient, slot, doctorStaff, request.doctorName(), request.appointmentDate(),
                request.startTime(), endTime, "WALK_IN", request.visitReason(), queueNumber, arrival);
        slot.book();
        return AppointmentResponse.from(appointments.save(appointment));
    }

    @Transactional
    public AppointmentResponse approve(ClinicPrincipal principal, UUID appointmentId) {
        ClinicStaff admin = verifiedAdmin(principal);
        Appointment appointment = findOwned(appointmentId, admin.getClinic().getId());
        try { appointment.approve(admin.getUser()); }
        catch (IllegalStateException exception) { throw new ApiException(HttpStatus.CONFLICT, exception.getMessage()); }
        alertPatient(appointment, AppointmentDecisionAlerts.Decision.APPROVED);
        return AppointmentResponse.from(appointment);
    }

    @Transactional
    public AppointmentResponse reject(ClinicPrincipal principal, UUID appointmentId, String reason) {
        ClinicStaff admin = verifiedAdmin(principal);
        Appointment appointment = findOwned(appointmentId, admin.getClinic().getId());
        try { appointment.reject(admin.getUser(), reason); }
        catch (IllegalStateException exception) { throw new ApiException(HttpStatus.CONFLICT, exception.getMessage()); }
        releaseSlot(appointment);
        alertPatient(appointment, AppointmentDecisionAlerts.Decision.REJECTED);
        return AppointmentResponse.from(appointment);
    }

    @Transactional
    public AppointmentResponse cancelByClinic(ClinicPrincipal principal, UUID appointmentId, String category, String reason) {
        ClinicStaff admin = verifiedAdmin(principal);
        String chosen = CANCELLATION_REASONS.stream().filter(option -> option.equalsIgnoreCase(category == null ? "" : category.trim()))
                .findFirst().orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Choose one of the listed cancellation reasons."));
        if (reason == null || reason.isBlank())
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a message for the patient.");
        Appointment appointment = findOwned(appointmentId, admin.getClinic().getId());
        // Patients need time to rearrange their day, so online bookings close to clinic cancellation an hour before.
        if ("ONLINE".equals(appointment.getBookingSource())) {
            LocalDateTime start = appointment.getDate().atTime(appointment.getStartTime());
            LocalDateTime cutoff = start.minus(CLINIC_CANCEL_NOTICE);
            if (!LocalDateTime.now(CLINIC_ZONE).isBefore(cutoff))
                throw new ApiException(HttpStatus.CONFLICT, "Clinics can only cancel a booking at least 1 hour before it starts. "
                        + "This one starts at " + appointment.getStartTime().format(CUTOFF_TIME) + ", so cancellation closed at "
                        + cutoff.toLocalTime().format(CUTOFF_TIME) + ".");
        }
        try { appointment.cancel(admin.getUser(), chosen + ": " + reason.trim()); }
        catch (IllegalStateException exception) { throw new ApiException(HttpStatus.CONFLICT, exception.getMessage()); }
        releaseSlot(appointment);
        alertPatient(appointment, AppointmentDecisionAlerts.Decision.CANCELLED);
        return AppointmentResponse.from(appointment);
    }

    private void alertPatient(Appointment appointment, AppointmentDecisionAlerts.Decision decision) {
        AppointmentDecisionAlerts.alertFor(appointment, decision).ifPresent(events::publishEvent);
    }

    private Appointment findOwned(UUID appointmentId, UUID clinicId) {
        return appointments.findByIdAndClinicId(appointmentId, clinicId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Appointment was not found."));
    }

    private void releaseSlot(Appointment appointment) {
        if (appointment.getSlot() != null) appointment.getSlot().release();
    }

    private ClinicStaff verifiedAdmin(ClinicPrincipal principal) {
        ClinicStaff membership = staff.findByUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No clinic registration exists for this account."));
        if (!"ADMIN".equals(membership.getStaffRole()))
            throw new ApiException(HttpStatus.FORBIDDEN, "Clinic administrator access is required.");
        verifiedClinic(principal);
        return membership;
    }

    /** A created slot a walk-in can take: bookable, not booked online, and not already over when the patient arrives. */
    private static boolean openForWalkIn(AppointmentSlot slot, LocalTime arrivalTime) {
        return slot.isAvailable() && slot.getBookedCount() < slot.getCapacity() && slot.getEndTime().isAfter(arrivalTime);
    }

    /** True when the doctor has a patient during this time or within the 10-minute buffer around it. */
    private boolean doctorBusy(UUID clinicId, LocalDate date, String doctor, LocalTime start, LocalTime end) {
        LocalTime from = start.toSecondOfDay() < BUFFER_MINUTES * 60 ? LocalTime.MIN : start.minusMinutes(BUFFER_MINUTES);
        LocalTime to = end.toSecondOfDay() > LocalTime.MAX.toSecondOfDay() - BUFFER_MINUTES * 60 ? LocalTime.MAX : end.plusMinutes(BUFFER_MINUTES);
        return appointments.hasDoctorOverlap(clinicId, date, doctor, from, to);
    }

    private static String nextReference() { return "PT-WI-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(); }

    private Clinic verifiedClinic(ClinicPrincipal principal) {
        ClinicStaff membership = staff.findByUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No clinic registration exists for this account."));
        Clinic clinic = membership.getClinic();
        if (!membership.getUser().isActive() || !clinic.isActive()) throw new ApiException(HttpStatus.FORBIDDEN, "This clinic account is disabled.");
        if (clinic.getVerificationStatus() != VerificationStatus.VERIFIED) throw new ApiException(HttpStatus.FORBIDDEN, "Clinic verification is required before managing appointments.");
        return clinic;
    }
}
