package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PatientBookingService {
    private static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    private static final int MAX_RANGE_DAYS = 93;
    /** How far ahead patients can book, so clinics have time to enter holidays and special hours. */
    static final int BOOKING_WINDOW_DAYS = 30;
    private static final int MAX_RECOMMENDED_DOCTORS = 5;
    private static final String GENERAL_PRACTICE = "General Practice";
    /** Older triage sessions stored this label before the specialty list was fixed. */
    private static final String OLD_GENERAL_PRACTICE = "General Practitioner";
    private static final String EMERGENCY_DEPARTMENT = "Emergency Department";
    /** Triage and clinic staff name some specialties differently, so triage results are translated to doctor specialties. */
    private static final Map<String, Set<String>> DOCTOR_SPECIALITIES = Map.of(
            GENERAL_PRACTICE, Set.of(GENERAL_PRACTICE, "Family Medicine"),
            "Women's Health", Set.of("Obstetrics & Gynaecology"),
            "Mental Health", Set.of("Psychiatry"),
            "Chronic Disease Management", Set.of("Internal Medicine", "Family Medicine"),
            "Vaccination", Set.of(GENERAL_PRACTICE, "Family Medicine"));
    private static final double EARTH_RADIUS_KM = 6371.0;
    /** Doctors patients can book first, then the nearest clinic, then the soonest opening. */
    private static final Comparator<DoctorRow> BEST_MATCH = Comparator
            .comparing((DoctorRow row) -> !row.bookable())
            .thenComparing(DoctorRow::distanceKm, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(DoctorRow::nextOpening, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(row -> row.doctor().getUser().getFullName());
    /** For an urgent assessment the soonest opening matters more than the distance. */
    private static final Comparator<DoctorRow> SOONEST_FIRST = Comparator
            .comparing((DoctorRow row) -> !row.bookable())
            .thenComparing(DoctorRow::nextOpening, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(DoctorRow::distanceKm, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(row -> row.doctor().getUser().getFullName());
    private final AppointmentSlotRepository slots;
    private final AppointmentRepository appointments;
    private final PatientRecordRepository patientRecords;
    private final ClinicPatientRepository clinicPatients;
    private final AiConsultationRepository consultations;
    private final AttendanceQrService attendanceQr;
    private final WaitEstimateService waitEstimates;
    private final ClinicScheduleService schedule;
    private final AppointmentReminderRepository reminders;
    private final ClinicStaffRepository staff;
    private final DoctorProfileRepository doctorProfiles;
    /** Next visit first, then past visits with the most recent first. */
    private static final Comparator<PatientBookingResponse> NEXT_VISIT_FIRST = (a, b) -> {
        if (!a.upcoming().equals(b.upcoming())) return a.upcoming() ? -1 : 1;
        int byTime = a.date().atTime(a.startTime()).compareTo(b.date().atTime(b.startTime()));
        return a.upcoming() ? byTime : -byTime;
    };

    public PatientBookingService(AppointmentSlotRepository slots, AppointmentRepository appointments,
                                 PatientRecordRepository patientRecords, ClinicPatientRepository clinicPatients,
                                 AiConsultationRepository consultations, AttendanceQrService attendanceQr,
                                 ClinicScheduleService schedule, AppointmentReminderRepository reminders,
                                 ClinicStaffRepository staff, DoctorProfileRepository doctorProfiles,
                                 WaitEstimateService waitEstimates) {
        this.slots = slots;
        this.appointments = appointments;
        this.patientRecords = patientRecords;
        this.clinicPatients = clinicPatients;
        this.consultations = consultations;
        this.attendanceQr = attendanceQr;
        this.waitEstimates = waitEstimates;
        this.schedule = schedule;
        this.reminders = reminders;
        this.staff = staff;
        this.doctorProfiles = doctorProfiles;
    }

    /**
     * Lists every doctor patients can book, nearest first when the patient shares their location, otherwise soonest
     * first. With a completed triage session, up to five doctors with open slots who treat the recommended specialty
     * are placed first (report section 4.6.2, FR12); when none is available, General Practice doctors are recommended
     * instead (use case 9, A1).
     */
    @Transactional(readOnly = true)
    public List<PatientDoctorResponse> doctors(ClinicPrincipal principal, LocalDate from, LocalDate to,
                                               Long triageSessionId, Double latitude, Double longitude) {
        requirePatient(principal);
        DateRange range = validRange(from, to);
        boolean located = latitude != null && longitude != null;
        if (located && (Math.abs(latitude) > 90 || Math.abs(longitude) > 180))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Location is not valid.");
        Map<UUID, List<AppointmentSlot>> openSlots = schedule.allowed(slots.findAvailableForPatients(
                        range.from(), range.to(), range.today(), range.now()), range.from(), range.to())
                .stream().filter(slot -> slot.getDoctorStaff() != null)
                .collect(Collectors.groupingBy(slot -> slot.getDoctorStaff().getId()));
        List<ClinicStaff> listed = staff.findListedDoctors();
        Map<UUID, DoctorProfile> profiles = doctorProfiles.findByUserIdIn(
                        listed.stream().map(doctor -> doctor.getUser().getId()).toList())
                .stream().collect(Collectors.toMap(profile -> profile.getUser().getId(), profile -> profile));
        AiConsultation triage = triageSessionId == null ? null : completedTriage(principal, triageSessionId);
        boolean urgent = triage != null && "URGENT".equals(triage.getUrgencyLevel());
        List<DoctorRow> ranked = listed.stream()
                .filter(doctor -> profiles.containsKey(doctor.getUser().getId()))
                .map(doctor -> new DoctorRow(doctor, profiles.get(doctor.getUser().getId()),
                        openSlots.getOrDefault(doctor.getId(), List.of()),
                        located ? distanceKm(latitude, longitude, doctor.getClinic()) : null))
                .sorted(urgent ? SOONEST_FIRST : BEST_MATCH).toList();

        String specialty = triage == null ? null : triage.getSpecialist();
        if (specialty == null || EMERGENCY_DEPARTMENT.equals(specialty))
            return ranked.stream().map(row -> row.response(null)).toList();
        String wanted = OLD_GENERAL_PRACTICE.equals(specialty) ? GENERAL_PRACTICE : specialty;
        String target = ranked.stream().anyMatch(row -> row.bookable() && row.treats(wanted)) ? wanted : GENERAL_PRACTICE;
        List<PatientDoctorResponse> recommended = new ArrayList<>();
        List<PatientDoctorResponse> others = new ArrayList<>();
        for (DoctorRow row : ranked) {
            if (recommended.size() < MAX_RECOMMENDED_DOCTORS && row.bookable() && row.treats(target)) {
                recommended.add(row.response(target));
            } else {
                others.add(row.response(null));
            }
        }
        recommended.addAll(others);
        return recommended;
    }

    @Transactional(readOnly = true)
    public List<PatientSlotResponse> slots(ClinicPrincipal principal, UUID doctorId, LocalDate from, LocalDate to) {
        requirePatient(principal);
        DateRange range = validRange(from, to);
        return schedule.allowed(slots.findAvailableForPatientDoctor(doctorId, range.from(), range.to(), range.today(), range.now()),
                        range.from(), range.to())
                .stream().map(PatientSlotResponse::from).toList();
    }

    @Transactional
    public PatientBookingResponse book(ClinicPrincipal principal, PatientBookingRequest request) {
        PatientRecord patientRecord = requirePatient(principal);
        // Two requests for different slots hold different slot locks, so this is what stops them both passing the time-clash check.
        patientRecords.findByIdForBooking(patientRecord.getId());
        AiConsultation triage = null;
        String visitReason;
        if (request.triageSessionId() != null) {
            triage = consultations.findOwnedForUpdate(request.triageSessionId(), principal.uid())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "The symptom assessment was not found."));
            requireBookableTriage(triage);
            Optional<Appointment> existing = appointments.findFirstByTriageConsultationIdAndStatusNotIn(
                    triage.getId(), List.of("CANCELLED", "REJECTED", "NO_SHOW"));
            if (existing.isPresent()) {
                Appointment linked = existing.get();
                // Same request repeated (for example after a dropped connection): return the original booking.
                if (linked.getSlot() != null && linked.getSlot().getId().equals(request.slotId()))
                    return PatientBookingResponse.from(linked, linked.getClinic());
                throw new ApiException(HttpStatus.CONFLICT,
                        "This symptom assessment is already linked to another appointment. Cancel that appointment to book a different time.");
            }
            visitReason = triageVisitReason(triage);
        } else {
            if (request.visitReason() == null || request.visitReason().isBlank())
                throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a reason for your visit.");
            visitReason = request.visitReason();
        }
        AppointmentSlot slot = slots.findByIdForBooking(request.slotId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "The selected appointment slot was not found."));
        Clinic clinic = slot.getClinic();
        requireBookable(slot);

        AppUser user = patientRecord.getAppUser();
        ClinicPatient clinicPatient = clinicPatients.findByClinicIdAndIcNumber(clinic.getId(), patientRecord.getIcNumber())
                .orElseGet(() -> new ClinicPatient(clinic, nextPatientReference(), user.getFullName(), user.getPhone(),
                        patientRecord.getIcNumber(), patientRecord.getDateOfBirth(), patientRecord.getGender(),
                        patientRecord.getEmergencyContact(), patientRecord.getKnownAllergies()));
        clinicPatient.update(user.getFullName(), user.getPhone(), patientRecord.getIcNumber(), patientRecord.getDateOfBirth(),
                patientRecord.getGender(), patientRecord.getEmergencyContact(), patientRecord.getKnownAllergies());
        clinicPatient.linkPatientRecord(patientRecord);
        clinicPatient = clinicPatients.save(clinicPatient);

        if (appointments.hasPatientRecordOverlap(patientRecord.getId(), slot.getDate(), slot.getStartTime(), slot.getEndTime()))
            throw new ApiException(HttpStatus.CONFLICT, "You already have an appointment during the selected time.");
        int queueNumber = appointments.maxQueueNumber(clinic.getId(), slot.getDate()) + 1;
        Appointment appointment = new Appointment(clinic, clinicPatient, slot, slot.getDoctorName(), slot.getDate(),
                slot.getStartTime(), slot.getEndTime(), "ONLINE", visitReason, queueNumber, null);
        appointment.linkTriage(triage);
        slot.book();
        return PatientBookingResponse.from(appointments.save(appointment), clinic);
    }

    @Transactional
    public PatientBookingResponse cancel(ClinicPrincipal principal, UUID appointmentId) {
        requirePatient(principal);
        Appointment appointment = appointments.findPatientAppointmentForUpdate(appointmentId, principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "The appointment was not found."));
        if ("CANCELLED".equals(appointment.getStatus()))
            return PatientBookingResponse.from(appointment, appointment.getClinic());
        if (!"ONLINE".equals(appointment.getBookingSource()) || appointment.getSlot() == null)
            throw new ApiException(HttpStatus.CONFLICT, "Only online appointments can be cancelled in the patient app.");
        if (!"WAITING".equals(appointment.getStatus()) && !"PENDING_REVIEW".equals(appointment.getStatus()))
            throw new ApiException(HttpStatus.CONFLICT, "This appointment can no longer be cancelled.");
        if (appointment.getAttendanceCheckedInAt() != null)
            throw new ApiException(HttpStatus.CONFLICT,
                    "You have already checked in at the clinic. Please speak to the clinic staff to cancel.");

        AppointmentSlot slot = slots.findByIdForBooking(appointment.getSlot().getId())
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "The appointment slot no longer exists."));
        appointment.cancel();
        slot.release();
        return PatientBookingResponse.from(appointment, appointment.getClinic());
    }

    /** Runs as one transaction, so any refusal or failure leaves the original booking and both slots unchanged. */
    @Transactional
    public PatientBookingResponse reschedule(ClinicPrincipal principal, UUID appointmentId, PatientRescheduleRequest request) {
        PatientRecord patientRecord = requirePatient(principal);
        patientRecords.findByIdForBooking(patientRecord.getId());
        Appointment appointment = appointments.findPatientAppointmentForUpdate(appointmentId, principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "The appointment was not found."));
        if (!"ONLINE".equals(appointment.getBookingSource()) || appointment.getSlot() == null)
            throw new ApiException(HttpStatus.CONFLICT, "Only online appointments can be rescheduled in the patient app.");
        UUID oldSlotId = appointment.getSlot().getId();
        // Same request repeated (for example after a dropped connection): the move has already happened.
        if (oldSlotId.equals(request.slotId())) return detailed(appointment);
        if (!"WAITING".equals(appointment.getStatus()) && !"PENDING_REVIEW".equals(appointment.getStatus()))
            throw new ApiException(HttpStatus.CONFLICT, "This appointment can no longer be rescheduled.");
        if (appointment.getAttendanceCheckedInAt() != null)
            throw new ApiException(HttpStatus.CONFLICT,
                    "You have already checked in at the clinic. Please speak to the clinic staff to change your appointment.");
        if (!appointment.getDate().atTime(appointment.getStartTime()).isAfter(LocalDateTime.now(CLINIC_ZONE)))
            throw new ApiException(HttpStatus.CONFLICT, "This appointment has already started and can no longer be rescheduled.");

        // Both slots are always locked in the same order, so two patients swapping times cannot deadlock.
        boolean oldFirst = oldSlotId.compareTo(request.slotId()) < 0;
        AppointmentSlot first = lockedSlot(oldFirst ? oldSlotId : request.slotId());
        AppointmentSlot second = lockedSlot(oldFirst ? request.slotId() : oldSlotId);
        AppointmentSlot oldSlot = oldFirst ? first : second;
        AppointmentSlot newSlot = oldFirst ? second : first;
        if (!newSlot.getClinic().getId().equals(appointment.getClinic().getId()))
            throw new ApiException(HttpStatus.CONFLICT, "Choose a new time at the same clinic.");
        if (!newSlot.getDoctorName().equalsIgnoreCase(appointment.getDoctorName()))
            throw new ApiException(HttpStatus.CONFLICT, "Choose a new time with the same doctor.");
        requireBookable(newSlot);
        if (appointments.hasOtherPatientRecordOverlap(patientRecord.getId(), appointment.getId(), newSlot.getDate(),
                newSlot.getStartTime(), newSlot.getEndTime()))
            throw new ApiException(HttpStatus.CONFLICT, "You already have an appointment during the selected time.");

        int queueNumber = appointments.maxQueueNumber(newSlot.getClinic().getId(), newSlot.getDate()) + 1;
        newSlot.book();
        oldSlot.release();
        appointment.moveTo(newSlot, queueNumber);
        // Reminders are logged once per appointment, so the old time's entries would block the new time's reminders.
        reminders.deleteByAppointmentId(appointment.getId());
        return detailed(appointment);
    }

    @Transactional(readOnly = true)
    public PatientBookingResponse appointment(ClinicPrincipal principal, UUID appointmentId) {
        requirePatient(principal);
        Appointment appointment = appointments.findPatientAppointment(appointmentId, principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "The appointment was not found."));
        return detailed(appointment);
    }

    @Transactional(readOnly = true)
    public List<PatientBookingResponse> appointments(ClinicPrincipal principal) {
        requirePatient(principal);
        return appointments.findByPatientPatientRecordAppUserFirebaseUidOrderByCreatedAtDesc(principal.uid()).stream()
                .map(this::detailed).sorted(NEXT_VISIT_FIRST).toList();
    }

    private PatientBookingResponse detailed(Appointment appointment) {
        AttendanceQrResponse qr = attendanceQr.patientQr(appointment);
        return PatientBookingResponse.from(appointment, appointment.getClinic(), qr, isUpcoming(appointment, qr),
                waitEstimates.estimate(appointment));
    }

    /** A visit stays upcoming until check-in closes, or until the consultation ends once checked in, but never past its day. */
    private static boolean isUpcoming(Appointment appointment, AttendanceQrResponse qr) {
        if (appointment.getDate().isBefore(LocalDate.now(CLINIC_ZONE))) return false;
        return switch (appointment.getStatus()) {
            case "IN_CONSULTATION" -> true;
            case "PENDING_REVIEW", "WAITING" -> appointment.getAttendanceCheckedInAt() != null
                    || !Instant.now().isAfter(qr.validUntil());
            default -> false;
        };
    }

    private AppointmentSlot lockedSlot(UUID slotId) {
        return slots.findByIdForBooking(slotId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "The selected appointment slot was not found."));
    }

    private void requireBookable(AppointmentSlot slot) {
        Clinic clinic = slot.getClinic();
        ZonedDateTime current = ZonedDateTime.now(CLINIC_ZONE);
        if (!clinic.isActive() || clinic.getVerificationStatus() != VerificationStatus.VERIFIED)
            throw new ApiException(HttpStatus.CONFLICT, "This clinic is not currently available for booking.");
        if (!slot.isAvailable() || slot.getBookedCount() >= slot.getCapacity()
                || slot.getDate().isBefore(current.toLocalDate())
                || (slot.getDate().equals(current.toLocalDate()) && !slot.getStartTime().isAfter(current.toLocalTime())))
            throw new ApiException(HttpStatus.CONFLICT, "That appointment slot is no longer available. Choose another time.");
        if (slot.getDate().isAfter(current.toLocalDate().plusDays(BOOKING_WINDOW_DAYS)))
            throw new ApiException(HttpStatus.CONFLICT, "Appointments can be booked up to 30 days ahead. Choose an earlier date.");
        schedule.requireAllows(clinic, slot.getDate(), slot.getStartTime(), slot.getEndTime());
    }

    private PatientRecord requirePatient(ClinicPrincipal principal) {
        if (principal == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "A valid Firebase ID token is required.");
        PatientRecord patient = patientRecords.findByAppUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "A registered patient account is required."));
        if (!"ACTIVE".equals(patient.getAccountStatus()) || !patient.getAppUser().isActive())
            throw new ApiException(HttpStatus.FORBIDDEN, "This patient account is disabled.");
        return patient;
    }

    private AiConsultation completedTriage(ClinicPrincipal principal, Long triageSessionId) {
        AiConsultation triage = consultations.findByIdAndPatientAppUserFirebaseUid(triageSessionId, principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "The symptom assessment was not found."));
        if (!"COMPLETED".equals(triage.getStatus()))
            throw new ApiException(HttpStatus.CONFLICT, "Finish the symptom assessment before using it for booking.");
        return triage;
    }

    private static void requireBookableTriage(AiConsultation triage) {
        if (!"COMPLETED".equals(triage.getStatus()) || triage.getUrgencyLevel() == null)
            throw new ApiException(HttpStatus.CONFLICT, "Finish the symptom assessment before using it for booking.");
        if ("EMERGENCY".equals(triage.getUrgencyLevel()))
            throw new ApiException(HttpStatus.CONFLICT,
                    "This assessment advises emergency care. Call 999 or go to the nearest emergency department.");
    }

    /** The clinic sees the stored triage result, not patient-edited text. Column limit is 500. */
    static String triageVisitReason(AiConsultation triage) {
        String reason = "AI symptom assessment (" + triage.getUrgencyLevel() + ", " + triage.getSpecialist() + "): "
                + triage.getSymptomSummary();
        return reason.length() <= 500 ? reason : reason.substring(0, 497) + "...";
    }

    private DateRange validRange(LocalDate from, LocalDate to) {
        ZonedDateTime current = ZonedDateTime.now(CLINIC_ZONE);
        LocalDate effectiveFrom = from == null || from.isBefore(current.toLocalDate()) ? current.toLocalDate() : from;
        LocalDate lastBookable = current.toLocalDate().plusDays(BOOKING_WINDOW_DAYS);
        if (effectiveFrom.isAfter(lastBookable))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Appointments can be booked up to 30 days ahead.");
        LocalDate effectiveTo = to == null ? effectiveFrom.plusDays(30) : to;
        if (effectiveTo.isAfter(lastBookable)) effectiveTo = lastBookable;
        if (effectiveTo.isBefore(effectiveFrom) || ChronoUnit.DAYS.between(effectiveFrom, effectiveTo) > MAX_RANGE_DAYS)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid appointment date range of up to 93 days.");
        return new DateRange(effectiveFrom, effectiveTo, current.toLocalDate(), current.toLocalTime());
    }

    private static String nextPatientReference() {
        return "PT-ON-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private record DateRange(LocalDate from, LocalDate to, LocalDate today, LocalTime now) {}

    /** Straight-line (great-circle) distance in km, or null when the clinic's position is unknown. */
    static Double distanceKm(double latitude, double longitude, Clinic clinic) {
        if (clinic.getLatitude() == null || clinic.getLongitude() == null) return null;
        double dLat = Math.toRadians(clinic.getLatitude() - latitude);
        double dLon = Math.toRadians(clinic.getLongitude() - longitude);
        double a = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(Math.toRadians(latitude))
                * Math.cos(Math.toRadians(clinic.getLatitude())) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(a));
    }

    private record DoctorRow(ClinicStaff doctor, DoctorProfile profile, List<AppointmentSlot> openSlots, Double distanceKm) {
        boolean bookable() { return !openSlots.isEmpty(); }
        LocalDateTime nextOpening() {
            return bookable() ? openSlots.getFirst().getDate().atTime(openSlots.getFirst().getStartTime()) : null;
        }
        boolean treats(String specialty) {
            return DOCTOR_SPECIALITIES.getOrDefault(specialty, Set.of(specialty)).stream()
                    .anyMatch(profile.getSpeciality().trim()::equalsIgnoreCase);
        }
        PatientDoctorResponse response(String recommendedFor) {
            return PatientDoctorResponse.from(doctor, profile, openSlots, recommendedFor, distanceKm);
        }
    }
}
