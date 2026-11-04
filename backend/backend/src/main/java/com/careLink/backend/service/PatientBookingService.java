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
    private static final int MAX_RECOMMENDED_CLINICS = 5;
    private static final String GENERAL_PRACTICE = "General Practice";
    private static final String EMERGENCY_DEPARTMENT = "Emergency Department";
    private final AppointmentSlotRepository slots;
    private final AppointmentRepository appointments;
    private final PatientRecordRepository patientRecords;
    private final ClinicPatientRepository clinicPatients;
    private final AiConsultationRepository consultations;
    private final AttendanceQrService attendanceQr;
    private final ClinicScheduleService schedule;
    /** Next visit first, then past visits with the most recent first. */
    private static final Comparator<PatientBookingResponse> NEXT_VISIT_FIRST = (a, b) -> {
        if (!a.upcoming().equals(b.upcoming())) return a.upcoming() ? -1 : 1;
        int byTime = a.date().atTime(a.startTime()).compareTo(b.date().atTime(b.startTime()));
        return a.upcoming() ? byTime : -byTime;
    };

    public PatientBookingService(AppointmentSlotRepository slots, AppointmentRepository appointments,
                                 PatientRecordRepository patientRecords, ClinicPatientRepository clinicPatients,
                                 AiConsultationRepository consultations, AttendanceQrService attendanceQr,
                                 ClinicScheduleService schedule) {
        this.slots = slots;
        this.appointments = appointments;
        this.patientRecords = patientRecords;
        this.clinicPatients = clinicPatients;
        this.consultations = consultations;
        this.attendanceQr = attendanceQr;
        this.schedule = schedule;
    }

    /**
     * Lists clinics with published slots, earliest availability first. With a completed triage session,
     * up to five clinics offering the recommended specialty are placed first (report section 4.6.2, FR12);
     * when none offers it, General Practice clinics are recommended instead (use case 9, A1).
     */
    @Transactional(readOnly = true)
    public List<PatientClinicResponse> clinics(ClinicPrincipal principal, LocalDate from, LocalDate to,
                                               Long triageSessionId) {
        requirePatient(principal);
        DateRange range = validRange(from, to);
        Map<Clinic, List<AppointmentSlot>> byClinic = slots.findAvailableForPatients(
                        range.from(), range.to(), range.today(), range.now())
                .stream().filter(schedule::allows)
                .collect(Collectors.groupingBy(AppointmentSlot::getClinic, LinkedHashMap::new, Collectors.toList()));
        String specialty = triageSessionId == null ? null : completedTriage(principal, triageSessionId).getSpecialist();
        if (specialty == null || EMERGENCY_DEPARTMENT.equals(specialty)) {
            return byClinic.entrySet().stream()
                    .map(entry -> PatientClinicResponse.from(entry.getKey(), entry.getValue(), null)).toList();
        }

        String target = byClinic.keySet().stream().anyMatch(clinic -> offers(clinic, specialty))
                ? specialty : GENERAL_PRACTICE;
        List<PatientClinicResponse> recommended = new ArrayList<>();
        List<PatientClinicResponse> others = new ArrayList<>();
        byClinic.forEach((clinic, clinicSlots) -> {
            if (recommended.size() < MAX_RECOMMENDED_CLINICS && offers(clinic, target)) {
                recommended.add(PatientClinicResponse.from(clinic, clinicSlots, target));
            } else {
                others.add(PatientClinicResponse.from(clinic, clinicSlots, null));
            }
        });
        recommended.addAll(others);
        return recommended;
    }

    @Transactional(readOnly = true)
    public List<PatientSlotResponse> slots(ClinicPrincipal principal, UUID clinicId, LocalDate from, LocalDate to) {
        requirePatient(principal);
        DateRange range = validRange(from, to);
        return slots.findAvailableForPatientClinic(clinicId, range.from(), range.to(), range.today(), range.now())
                .stream().filter(schedule::allows).map(PatientSlotResponse::from).toList();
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
                    triage.getId(), List.of("CANCELLED", "REJECTED"));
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
        ZonedDateTime current = ZonedDateTime.now(CLINIC_ZONE);
        if (!clinic.isActive() || clinic.getVerificationStatus() != VerificationStatus.VERIFIED)
            throw new ApiException(HttpStatus.CONFLICT, "This clinic is not currently available for booking.");
        if (!slot.isAvailable() || slot.getBookedCount() >= slot.getCapacity()
                || slot.getDate().isBefore(current.toLocalDate())
                || (slot.getDate().equals(current.toLocalDate()) && !slot.getStartTime().isAfter(current.toLocalTime())))
            throw new ApiException(HttpStatus.CONFLICT, "That appointment slot is no longer available. Choose another time.");
        schedule.requireAllows(clinic, slot.getDate(), slot.getStartTime(), slot.getEndTime());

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
        return PatientBookingResponse.from(appointment, appointment.getClinic(), qr, isUpcoming(appointment, qr));
    }

    /** A visit stays upcoming until check-in closes, or until the consultation ends once the patient has checked in. */
    private static boolean isUpcoming(Appointment appointment, AttendanceQrResponse qr) {
        return switch (appointment.getStatus()) {
            case "IN_CONSULTATION" -> true;
            case "PENDING_REVIEW", "WAITING" -> appointment.getAttendanceCheckedInAt() != null
                    || !Instant.now().isAfter(qr.validUntil());
            default -> false;
        };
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

    private static boolean offers(Clinic clinic, String specialty) {
        return clinic.getSpecialities().stream().anyMatch(value -> value.trim().equalsIgnoreCase(specialty));
    }

    private DateRange validRange(LocalDate from, LocalDate to) {
        ZonedDateTime current = ZonedDateTime.now(CLINIC_ZONE);
        LocalDate effectiveFrom = from == null || from.isBefore(current.toLocalDate()) ? current.toLocalDate() : from;
        LocalDate effectiveTo = to == null ? effectiveFrom.plusDays(30) : to;
        if (effectiveTo.isBefore(effectiveFrom) || ChronoUnit.DAYS.between(effectiveFrom, effectiveTo) > MAX_RANGE_DAYS)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid appointment date range of up to 93 days.");
        return new DateRange(effectiveFrom, effectiveTo, current.toLocalDate(), current.toLocalTime());
    }

    private static String nextPatientReference() {
        return "PT-ON-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private record DateRange(LocalDate from, LocalDate to, LocalDate today, LocalTime now) {}
}
