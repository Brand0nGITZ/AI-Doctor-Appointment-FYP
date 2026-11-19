package com.careLink.backend.service;

import com.careLink.backend.entity.Appointment;
import com.careLink.backend.entity.PatientDevice;
import com.careLink.backend.entity.PatientRecord;
import com.careLink.backend.repository.PatientDeviceRepository;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Tells the patient when the clinic cancels their appointment, or when their medical report is ready (CLI-142).
 * These are not reminders, so the reminder switch does not apply. The clinic's reason stays in the app, off the
 * lock screen.
 */
@Service
public class AppointmentDecisionAlerts {
    public record Alert(Long patientRecordId, String title, String body, Map<String, String> data) {}

    private static final Logger log = LoggerFactory.getLogger(AppointmentDecisionAlerts.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    private final PatientDeviceRepository devices;
    private final PushNotificationSender sender;

    public AppointmentDecisionAlerts(PatientDeviceRepository devices, PushNotificationSender sender) {
        this.devices = devices;
        this.sender = sender;
    }

    /** Empty for a walk-in patient with no app account. */
    public static Optional<Alert> alertFor(Appointment appointment) {
        PatientRecord patient = appointment.getPatient().getPatientRecord();
        if (patient == null) return Optional.empty();
        String clinic = appointment.getClinic().getName();
        String when = appointment.getDate().format(DATE) + " at " + appointment.getStartTime().format(TIME);
        String body = clinic + " cancelled your appointment on " + when + ". Tap for details.";
        return Optional.of(new Alert(patient.getId(), "Appointment cancelled", body, Map.of(
                "type", "APPOINTMENT_UPDATE", "appointmentId", appointment.getId().toString())));
    }

    /** Runs only after the decision is saved. The status still shows in the app if delivery fails. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void deliver(Alert alert) {
        List<PatientDevice> targets = devices.findByPatientId(alert.patientRecordId());
        for (PatientDevice device : targets) {
            PushNotificationSender.Result result = sender.send(device.getFcmToken(), alert.title(), alert.body(), alert.data());
            if (result.tokenInvalid()) devices.delete(device);
            if (!result.sent()) log.warn("Appointment alert not delivered: {}", result.error());
        }
    }
}
