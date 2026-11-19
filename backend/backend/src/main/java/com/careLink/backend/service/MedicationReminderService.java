package com.careLink.backend.service;

import static com.careLink.backend.entity.AppointmentReminder.*;

import com.careLink.backend.dto.MedicationScheduleResponse;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.MedicationDoseRepository;
import com.careLink.backend.repository.PatientDeviceRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Medication reminders (P-FR18). Doses are scheduled once the invoice is paid, because a paid treatment can no
 * longer be edited. Every send, skip and failure is written on the dose.
 */
@Service
public class MedicationReminderService {
    static final Duration SNOOZE = Duration.ofMinutes(10);
    /** Medicines with no set time stay on the patient's list for this long after payment. */
    static final Duration AS_NEEDED_SHOWN_FOR = Duration.ofDays(7);
    /** Times are worded here, in Malaysian time, so a phone set to another time zone still shows the agreed times. */
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);

    private final MedicationDoseRepository doses;
    private final PatientDeviceRepository devices;
    private final PushNotificationSender sender;
    private final PatientNotificationService patients;

    public MedicationReminderService(MedicationDoseRepository doses, PatientDeviceRepository devices,
            PushNotificationSender sender, PatientNotificationService patients) {
        this.doses = doses;
        this.devices = devices;
        this.sender = sender;
        this.patients = patients;
    }

    /** Called in the same transaction that marks the invoice paid. Walk-ins without an app account get no doses. */
    public void scheduleFor(Invoice invoice) {
        Treatment treatment = invoice.getTreatment();
        Appointment appointment = treatment.getAppointment();
        PatientRecord patient = appointment == null ? null : appointment.getPatient().getPatientRecord();
        if (patient == null) return;
        ZoneId zone = AppointmentReminderService.zoneOf(treatment.getClinic());
        for (TreatmentPrescription prescription : treatment.getPrescriptions()) {
            List<Instant> due = MedicationSchedule.dueTimes(MedicationSchedule.timesFor(prescription),
                    prescription.getDosage(), prescription.getQuantity(), invoice.getPaidAt(), zone);
            for (int index = 0; index < due.size(); index++) {
                doses.save(new MedicationDose(prescription, patient, index + 1, due.get(index)));
            }
        }
    }

    /** Medicines due together go out as one notification. */
    @Transactional
    public void sendDueReminders(Instant now) {
        Map<String, List<MedicationDose>> groups = doses.findRemindersDue(now).stream().collect(Collectors.groupingBy(
                dose -> dose.getPatient().getId() + "|" + dose.getRemindAt(), LinkedHashMap::new, Collectors.toList()));
        groups.values().forEach(group -> deliver(group, now));
    }

    private void deliver(List<MedicationDose> group, Instant now) {
        MedicationDose first = group.get(0);
        // After a long server outage, a reminder for a dose that is already missed would only mislead.
        if (MedicationDose.MISSED.equals(first.statusAt(now))) {
            record(group, SKIPPED, "The dose was already missed.");
            return;
        }
        PatientRecord patient = first.getPatient();
        if (!patient.isMedicationRemindersEnabled()) {
            record(group, SKIPPED, "The patient turned medicine reminders off.");
            return;
        }
        List<PatientDevice> targets = devices.findByPatientId(patient.getId());
        if (targets.isEmpty()) {
            record(group, FAILED, "No device is registered for push notifications.");
            return;
        }
        String title = group.size() == 1 ? "Time to take your medicine" : "Time to take " + group.size() + " medicines";
        String body = group.stream().map(MedicationReminderService::line).collect(Collectors.joining(", "));
        int sent = 0;
        List<String> errors = new ArrayList<>();
        for (PatientDevice device : targets) {
            PushNotificationSender.Result result = sender.send(device.getFcmToken(), title, body, Map.of("type", "MEDICATION_REMINDER"));
            if (result.sent()) {
                sent++;
            } else {
                errors.add(result.error());
                if (result.tokenInvalid()) devices.delete(device);
            }
        }
        if (sent > 0) record(group, SENT, "Delivered to " + sent + " of " + targets.size() + " device(s).");
        else record(group, FAILED, String.join("; ", errors));
    }

    private static void record(List<MedicationDose> group, String status, String detail) {
        group.forEach(dose -> dose.recordDelivery(status, detail));
    }

    private static String line(MedicationDose dose) {
        TreatmentPrescription prescription = dose.getPrescription();
        return prescription.getMedicationName() + ": " + MedicationSchedule.instruction(prescription.getDosage());
    }

    @Transactional(readOnly = true)
    public MedicationScheduleResponse schedule(ClinicPrincipal principal, Instant now) {
        PatientRecord patient = patients.requirePatient(principal);
        return scheduleOf(patient, now);
    }

    @Transactional
    public MedicationScheduleResponse markTaken(ClinicPrincipal principal, UUID doseId, Instant now) {
        PatientRecord patient = patients.requirePatient(principal);
        MedicationDose dose = doses.findByIdAndPatientId(doseId, patient.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "This dose was not found."));
        switch (dose.statusAt(now)) {
            case MedicationDose.UPCOMING -> throw new ApiException(HttpStatus.CONFLICT, "This dose is not due yet.");
            case MedicationDose.MISSED -> throw new ApiException(HttpStatus.CONFLICT, "This dose has been marked as missed.");
            case MedicationDose.DUE -> dose.markTaken(now);
            default -> { }
        }
        return scheduleOf(patient, now);
    }

    @Transactional
    public MedicationScheduleResponse snooze(ClinicPrincipal principal, Instant now) {
        PatientRecord patient = patients.requirePatient(principal);
        List<MedicationDose> due = doses.findForPatientBetween(patient.getId(), now.minus(MedicationDose.MISSED_AFTER), now.plusSeconds(1))
                .stream().filter(dose -> MedicationDose.DUE.equals(dose.statusAt(now))).toList();
        if (due.isEmpty()) throw new ApiException(HttpStatus.CONFLICT, "No dose is due right now.");
        due.forEach(dose -> dose.snoozeUntil(now.plus(SNOOZE)));
        return scheduleOf(patient, now);
    }

    private MedicationScheduleResponse scheduleOf(PatientRecord patient, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, DISPLAY_ZONE);
        Instant startOfDay = today.atStartOfDay(DISPLAY_ZONE).toInstant();
        // A dose due late last night can still be due after midnight.
        Instant from = startOfDay.isBefore(now.minus(MedicationDose.MISSED_AFTER)) ? startOfDay : now.minus(MedicationDose.MISSED_AFTER);
        Instant to = today.plusDays(1).atStartOfDay(DISPLAY_ZONE).toInstant();
        List<MedicationScheduleResponse.Dose> shown = doses.findForPatientBetween(patient.getId(), from, to).stream()
                .map(dose -> toDose(dose, now)).toList();
        List<MedicationScheduleResponse.AsNeeded> asNeeded = doses
                .findPaidPrescriptionsSince(patient.getId(), now.minus(AS_NEEDED_SHOWN_FOR)).stream()
                .filter(prescription -> MedicationSchedule.timesFor(prescription.getDosage()).isEmpty())
                .map(prescription -> new MedicationScheduleResponse.AsNeeded(prescription.getMedicationName(),
                        prescription.getDosage(), prescription.getTreatment().getDoctorName()))
                .toList();
        Optional<MedicationDose> nextDose = doses.findFirstByPatientIdAndTakenAtIsNullAndDueAtAfterOrderByDueAtAsc(patient.getId(), now);
        // The next dose can be tomorrow, so its medicines cannot be read from today's list.
        List<String> nextDoseMedicines = nextDose.stream()
                .flatMap(next -> doses.findForPatientBetween(patient.getId(), next.getDueAt(), next.getDueAt().plusMillis(1)).stream())
                .filter(dose -> dose.getTakenAt() == null)
                .map(dose -> dose.getPrescription().getMedicationName())
                .toList();
        return new MedicationScheduleResponse(shown, asNeeded, nextDose.map(dose -> nextDoseLabel(dose.getDueAt(), today)).orElse(null),
                nextDoseMedicines, patient.isMedicationRemindersEnabled());
    }

    private static String timeLabel(Instant at) {
        return at.atZone(DISPLAY_ZONE).format(TIME).toUpperCase(Locale.ENGLISH);
    }

    private static String nextDoseLabel(Instant at, LocalDate today) {
        LocalDate day = LocalDate.ofInstant(at, DISPLAY_ZONE);
        String label = day.equals(today) ? "Today" : day.equals(today.plusDays(1)) ? "Tomorrow" : day.format(DATE);
        return label + " at " + timeLabel(at);
    }

    private static MedicationScheduleResponse.Dose toDose(MedicationDose dose, Instant now) {
        TreatmentPrescription prescription = dose.getPrescription();
        return new MedicationScheduleResponse.Dose(dose.getId(), prescription.getMedicationName(),
                MedicationSchedule.instruction(prescription.getDosage()), prescription.getTreatment().getDoctorName(),
                timeLabel(dose.getDueAt()), dose.statusAt(now), dose.getDoseNumber(),
                MedicationSchedule.totalDoses(prescription.getDosage(), prescription.getQuantity()));
    }
}
