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
 * Tells the patient when a clinic approves, rejects or cancels an appointment. These are not reminders,
 * so the reminder switch does not apply. The clinic's reason stays in the app, off the lock screen.
 */
@Service
public class AppointmentDecisionAlerts {
    public enum Decision { APPROVED, REJECTED, CANCELLED }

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
    public static Optional<Alert> alertFor(Appointment appointment, Decision decision) {
        PatientRecord patient = appointment.getPatient().getPatientRecord();
        if (patient == null) return Optional.empty();
        String clinic = appointment.getClinic().getName();
        String when = appointment.getDate().format(DATE) + " at " + appointment.getStartTime().format(TIME);
        String title = switch (decision) {
            case APPROVED -> "Appointment confirmed";
            case REJECTED -> "Appointment request rejected";
            case CANCELLED -> "Appointment cancelled";
        };
        String body = switch (decision) {
            case APPROVED -> clinic + " confirmed your appointment on " + when + ".";
            case REJECTED -> clinic + " could not accept your request for " + when + ". Tap for details.";
            case CANCELLED -> clinic + " cancelled your appointment on " + when + ". Tap for details.";
        };
        return Optional.of(new Alert(patient.getId(), title, body, Map.of(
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
