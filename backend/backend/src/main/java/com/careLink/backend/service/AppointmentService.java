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
    private static final int WALK_IN_MINUTES = 15;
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
            Map<LocalTime, WalkInOptionsResponse.AvailableTime> timesByStart = new TreeMap<>();
            daySlots.stream()
                    .filter(slot -> slot.getDoctorName().equals(doctor) && slot.isAvailable() && slot.getBookedCount() < slot.getCapacity())
                    .flatMap(slot -> fifteenMinuteStarts(slot, arrivalTime).stream())
                    .filter(time -> !appointments.hasDoctorOverlap(clinic.getId(), date, doctor, time.startTime(), time.endTime()))
                    .forEach(time -> timesByStart.put(time.startTime(), time));

            LocalTime directStart = roundUpQuarterHour(arrivalTime);
            LocalTime directEnd = directStart.plusMinutes(WALK_IN_MINUTES);
            if (directEnd.isAfter(directStart)
                    && !appointments.hasDoctorOverlap(clinic.getId(), date, doctor, directStart, directEnd)) {
                AppointmentSlot publishedSlot = daySlots.stream()
                        .filter(slot -> slot.getDoctorName().equals(doctor) && slot.isAvailable()
                                && slot.getBookedCount() < slot.getCapacity()
                                && !directStart.isBefore(slot.getStartTime()) && !directEnd.isAfter(slot.getEndTime()))
                        .findFirst().orElse(null);
                timesByStart.put(directStart, new WalkInOptionsResponse.AvailableTime(
                        publishedSlot == null ? null : publishedSlot.getId(), directStart, directEnd));
            }
            List<WalkInOptionsResponse.AvailableTime> times = List.copyOf(timesByStart.values());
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
        LocalTime endTime = request.startTime().plusMinutes(WALK_IN_MINUTES);
        if (!endTime.isAfter(request.startTime()) || request.startTime().isBefore(roundUpQuarterHour(request.arrivalTime())))
            throw new ApiException(HttpStatus.CONFLICT, "That doctor and 15-minute time are no longer available. Choose another option.");
        AppointmentSlot slot = null;
        if (request.slotId() != null) {
            slot = slots.findByIdAndClinicId(request.slotId(), clinic.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "The selected online appointment slot was not found."));
            if (!slot.isAvailable() || slot.getBookedCount() >= slot.getCapacity()
                    || !slot.getDate().equals(request.appointmentDate())
                    || !slot.getDoctorName().equals(request.doctorName().trim())
                    || request.startTime().isBefore(slot.getStartTime()) || endTime.isAfter(slot.getEndTime()))
                throw new ApiException(HttpStatus.CONFLICT, "That published slot is no longer available. Choose another option.");
            if (slot.getDoctorStaff() != null) doctorStaff = slot.getDoctorStaff();
        }
        if (appointments.hasDoctorOverlap(clinic.getId(), request.appointmentDate(), request.doctorName().trim(), request.startTime(), endTime))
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
        if (slot != null) slot.book();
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
    public AppointmentResponse cancelByClinic(ClinicPrincipal principal, UUID appointmentId, String reason) {
        ClinicStaff admin = verifiedAdmin(principal);
        Appointment appointment = findOwned(appointmentId, admin.getClinic().getId());
        try { appointment.cancel(admin.getUser(), reason); }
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

    private List<WalkInOptionsResponse.AvailableTime> fifteenMinuteStarts(AppointmentSlot slot, LocalTime arrivalTime) {
        List<WalkInOptionsResponse.AvailableTime> result = new ArrayList<>();
        LocalTime start = slot.getStartTime().isBefore(arrivalTime) ? roundUpQuarterHour(arrivalTime) : slot.getStartTime();
        while (!start.plusMinutes(WALK_IN_MINUTES).isAfter(slot.getEndTime())) {
            result.add(new WalkInOptionsResponse.AvailableTime(slot.getId(), start, start.plusMinutes(WALK_IN_MINUTES)));
            start = start.plusMinutes(WALK_IN_MINUTES);
        }
        return result;
    }

    private static LocalTime roundUpQuarterHour(LocalTime time) {
        int minutes = time.getHour() * 60 + time.getMinute();
        int rounded = ((minutes + 14) / 15) * 15;
        return LocalTime.of((rounded / 60) % 24, rounded % 60);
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
