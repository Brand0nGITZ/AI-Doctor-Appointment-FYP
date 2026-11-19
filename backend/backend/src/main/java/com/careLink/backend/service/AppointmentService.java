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
    private final ClinicScheduleExceptionRepository scheduleExceptions;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public AppointmentService(AppointmentRepository appointments, AppointmentSlotRepository slots,
                              ClinicPatientRepository patients, PatientRecordRepository patientRecords,
                              ClinicStaffRepository staff, ApplicationEventPublisher events,
                              ClinicScheduleExceptionRepository scheduleExceptions) {
        this(appointments, slots, patients, patientRecords, staff, events, scheduleExceptions, Clock.system(CLINIC_ZONE));
    }

    AppointmentService(AppointmentRepository appointments, AppointmentSlotRepository slots,
                       ClinicPatientRepository patients, PatientRecordRepository patientRecords,
                       ClinicStaffRepository staff, ApplicationEventPublisher events,
                       ClinicScheduleExceptionRepository scheduleExceptions, Clock clock) {
        this.appointments = appointments; this.slots = slots; this.patients = patients;
        this.patientRecords = patientRecords; this.staff = staff; this.events = events;
        this.scheduleExceptions = scheduleExceptions; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> list(ClinicPrincipal principal, LocalDate from, LocalDate to) {
        Clinic clinic = verifiedClinic(principal);
        if (from == null || to == null || to.isBefore(from) || Duration.between(from.atStartOfDay(), to.plusDays(1).atStartOfDay()).toDays() > 94)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid appointment date range of up to 93 days.");
        return appointments.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), from, to)
                .stream().map(AppointmentResponse::from).toList();
    }

    /** Who can see a walk-in who arrives now: every active doctor, with the earliest time they are free today. */
    @Transactional(readOnly = true)
    public WalkInOptionsResponse options(ClinicPrincipal principal) {
        Clinic clinic = verifiedClinic(principal);
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(CLINIC_ZONE));
        return options(clinic, now);
    }

    private WalkInOptionsResponse options(Clinic clinic, ZonedDateTime now) {
        LocalDate today = now.toLocalDate();
        Optional<ClinicHours.TimeRange> hours = todaysHours(clinic, today);
        List<String> doctors = doctorNames(clinic);
        if (hours.isEmpty() || !now.toLocalTime().isBefore(hours.get().end())) {
            String message = hours.isEmpty() ? "The clinic is closed today, so walk-ins cannot be registered."
                    : "The clinic closed at " + hours.get().end().format(CUTOFF_TIME) + " today, so walk-ins cannot be registered.";
            return new WalkInOptionsResponse(today, now.toLocalTime(), false, message, WalkInPlanner.MINUTES, null,
                    doctors.stream().map(name -> new WalkInOptionsResponse.DoctorOption(name, false, false, 0, null, null)).toList());
        }
        List<Appointment> day = appointments.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), today, today);
        List<WalkInOptionsResponse.DoctorOption> options = doctors.stream().map(name -> {
            List<Appointment> doctorDay = forDoctor(day, name);
            Optional<WalkInPlanner.Plan> plan = WalkInPlanner.plan(doctorDay, hours.get(), now.toLocalTime(), now.toInstant(), BUFFER_MINUTES);
            boolean consulting = doctorDay.stream().anyMatch(item -> "IN_CONSULTATION".equals(item.getStatus()));
            return plan.map(found -> new WalkInOptionsResponse.DoctorOption(name, true, found.inConsultation(),
                            found.patientsAhead(), found.start(), found.end()))
                    .orElseGet(() -> new WalkInOptionsResponse.DoctorOption(name, false, consulting, 0, null, null));
        }).toList();
        // Soonest first; on a tie, the doctor with fewer patients waiting.
        String recommended = options.stream().filter(WalkInOptionsResponse.DoctorOption::available)
                .min(Comparator.comparing(WalkInOptionsResponse.DoctorOption::estimatedStart)
                        .thenComparingInt(WalkInOptionsResponse.DoctorOption::patientsAhead))
                .map(WalkInOptionsResponse.DoctorOption::doctorName).orElse(null);
        String message = recommended == null ? "No doctor can see another walk-in before the clinic closes at "
                + hours.get().end().format(CUTOFF_TIME) + "." : null;
        return new WalkInOptionsResponse(today, now.toLocalTime(), true, message, WalkInPlanner.MINUTES, recommended, options);
    }

    /** A patient this clinic has seen before, so the front desk does not type their details again. */
    @Transactional(readOnly = true)
    public WalkInOptionsResponse.KnownPatient findPatient(ClinicPrincipal principal, String icNumber) {
        Clinic clinic = verifiedClinic(principal);
        return patients.findByClinicIdAndIcNumber(clinic.getId(), icNumber == null ? "" : icNumber.trim())
                .map(patient -> new WalkInOptionsResponse.KnownPatient(true, patient.getFullName(), patient.getPhone(), patient.getGender()))
                .orElse(new WalkInOptionsResponse.KnownPatient(false, null, null, null));
    }

    /**
     * Adds a walk-in to a doctor's queue today: the chosen doctor, or the one who can see them soonest. The patient is
     * at the counter, so they are checked in at once, and any open slot during their time is closed to online booking.
     */
    @Transactional
    public AppointmentResponse registerWalkIn(ClinicPrincipal principal, WalkInRequest request) {
        ClinicStaff desk = staff.findByUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No clinic registration exists for this account."));
        Clinic clinic = verifiedClinic(principal);
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(CLINIC_ZONE));
        LocalDate today = now.toLocalDate();
        String icNumber = request.icNumber().trim();
        LocalDate dateOfBirth = MalaysianIc.dateOfBirth(icNumber, today)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "The first six digits of the IC number are not a valid date of birth."));

        WalkInOptionsResponse options = options(clinic, now);
        if (!options.open()) throw new ApiException(HttpStatus.CONFLICT, options.message());
        String wanted = request.doctorName() == null ? "" : request.doctorName().trim();
        WalkInOptionsResponse.DoctorOption doctor;
        if (wanted.isEmpty()) {
            if (options.recommendedDoctor() == null) throw new ApiException(HttpStatus.CONFLICT, options.message());
            doctor = options.doctors().stream().filter(item -> item.doctorName().equals(options.recommendedDoctor())).findFirst().orElseThrow();
        } else {
            doctor = options.doctors().stream().filter(item -> item.doctorName().equalsIgnoreCase(wanted)).findFirst()
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Select a doctor from the clinic doctor list."));
            if (!doctor.available()) throw new ApiException(HttpStatus.CONFLICT, doctor.doctorName()
                    + " cannot see another walk-in before the clinic closes. Choose another doctor or No preference.");
        }
        ClinicStaff doctorStaff = staff.findByClinicIdAndStaffRoleOrderByUserFullNameAsc(clinic.getId(), "DOCTOR").stream()
                .filter(member -> member.getUser().isActive() && member.getUser().getFullName().equalsIgnoreCase(doctor.doctorName()))
                .findFirst().orElse(null);
        LocalTime start = doctor.estimatedStart(), end = doctor.estimatedEnd();

        PatientRecord patientRecord = patientRecords.findByIcNumber(icNumber)
                .orElseGet(() -> new PatientRecord(icNumber, dateOfBirth, request.gender(), null, null));
        patientRecord.update(dateOfBirth, request.gender(), patientRecord.getEmergencyContact(), patientRecord.getKnownAllergies());
        patientRecord = patientRecords.save(patientRecord);
        ClinicPatient patient = patients.findByClinicIdAndIcNumber(clinic.getId(), icNumber)
                .orElseGet(() -> new ClinicPatient(clinic, nextReference(), request.fullName().trim(), request.phone().trim(), icNumber,
                        dateOfBirth, request.gender(), null, null));
        patient.update(request.fullName().trim(), request.phone().trim(), icNumber, dateOfBirth, request.gender(),
                patient.getEmergencyContact(), patient.getKnownAllergies());
        patient.linkPatientRecord(patientRecord);
        patient = patients.save(patient);
        if (appointments.hasPatientOverlap(clinic.getId(), patient.getId(), today, start, end))
            throw new ApiException(HttpStatus.CONFLICT, "This patient already has an appointment at this clinic during that time.");

        // Online booking only checks the slot, so close every open slot the walk-in now takes.
        List<AppointmentSlot> taken = slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), today, today).stream()
                .filter(slot -> slot.getDoctorName().equalsIgnoreCase(doctor.doctorName()) && slot.isAvailable()
                        && slot.getBookedCount() < slot.getCapacity()
                        && slot.getStartTime().isBefore(end) && slot.getEndTime().isAfter(start))
                .toList();
        taken.forEach(AppointmentSlot::book);
        int queueNumber = appointments.maxQueueNumber(clinic.getId(), today) + 1;
        String reason = request.visitReason() == null || request.visitReason().isBlank() ? "Walk-in" : request.visitReason().trim();
        Appointment appointment = new Appointment(clinic, patient, taken.isEmpty() ? null : taken.get(0), doctorStaff, doctor.doctorName(),
                today, start, end, "WALK_IN", reason, queueNumber, now.toInstant());
        appointment.checkIn(desk.getUser(), now.toInstant());
        return AppointmentResponse.from(appointments.save(appointment));
    }

    private List<String> doctorNames(Clinic clinic) {
        List<ClinicStaff> registered = staff.findByClinicIdAndStaffRoleOrderByUserFullNameAsc(clinic.getId(), "DOCTOR")
                .stream().filter(member -> member.getUser().isActive()).toList();
        return registered.isEmpty() ? DOCTORS : registered.stream().map(member -> member.getUser().getFullName()).toList();
    }

    private static List<Appointment> forDoctor(List<Appointment> day, String doctorName) {
        return day.stream().filter(item -> item.getDoctorName() != null && item.getDoctorName().equalsIgnoreCase(doctorName)).toList();
    }

    private Optional<ClinicHours.TimeRange> todaysHours(Clinic clinic, LocalDate today) {
        return ClinicHours.resolve(clinic, today, scheduleExceptions.findByClinicIdAndDate(clinic.getId(), today).orElse(null));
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
        AppointmentDecisionAlerts.alertFor(appointment).ifPresent(events::publishEvent);
        return AppointmentResponse.from(appointment);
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
