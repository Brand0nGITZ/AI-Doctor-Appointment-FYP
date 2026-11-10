package com.careLink.backend.service;

import static com.careLink.backend.entity.AppointmentReminder.*;

import com.careLink.backend.entity.*;
import com.careLink.backend.repository.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sends a reminder 24 hours and 1 hour before each online appointment (portfolio 4.6.3).
 * Every decision, including skips and failures, is written to appointment_reminders, which
 * also guarantees each reminder is sent at most once.
 */
@Service
public class AppointmentReminderService {
    static final Duration DAY_BEFORE_LEAD = Duration.ofHours(24);
    static final Duration HOUR_BEFORE_LEAD = Duration.ofHours(1);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    private final AppointmentRepository appointments;
    private final AppointmentReminderRepository reminders;
    private final PatientDeviceRepository devices;
    private final PushNotificationSender sender;

    public AppointmentReminderService(AppointmentRepository appointments, AppointmentReminderRepository reminders,
            PatientDeviceRepository devices, PushNotificationSender sender) {
        this.appointments = appointments;
        this.reminders = reminders;
        this.devices = devices;
        this.sender = sender;
    }

    @Transactional
    public void sendDueReminders(Instant now) {
        LocalDate today = LocalDate.ofInstant(now, ZoneId.of("Asia/Kuala_Lumpur"));
        List<Appointment> upcoming = appointments.findUpcomingOnlineWithPatientAccount(today.minusDays(1), today.plusDays(2));
        if (upcoming.isEmpty()) return;
        Map<UUID, Set<String>> handled = reminders.findByAppointmentIdIn(upcoming.stream().map(Appointment::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(reminder -> reminder.getAppointment().getId(),
                        Collectors.mapping(AppointmentReminder::getReminderType, Collectors.toSet())));
        for (Appointment appointment : upcoming) {
            Instant start = startOf(appointment);
            String type = dueType(start, now);
            if (type == null || handled.getOrDefault(appointment.getId(), Set.of()).contains(type)) continue;
            reminders.save(deliver(appointment, type, start, now));
        }
    }

    /** The closest reminder whose time has come; the day-before reminder is dropped once the hour-before one is due. */
    static String dueType(Instant start, Instant now) {
        if (!now.isBefore(start)) return null;
        if (!now.isBefore(start.minus(HOUR_BEFORE_LEAD))) return HOUR_BEFORE;
        if (!now.isBefore(start.minus(DAY_BEFORE_LEAD))) return DAY_BEFORE;
        return null;
    }

    private AppointmentReminder deliver(Appointment appointment, String type, Instant start, Instant now) {
        Duration lead = HOUR_BEFORE.equals(type) ? HOUR_BEFORE_LEAD : DAY_BEFORE_LEAD;
        // Older requests were confirmed when the clinic approved them; newer bookings are confirmed when made.
        Instant confirmedAt = appointment.getReviewedAt() == null ? appointment.getCreatedAt() : appointment.getReviewedAt();
        if (confirmedAt.isAfter(start.minus(lead))) {
            return new AppointmentReminder(appointment, type, SKIPPED, "Confirmed after the reminder time.");
        }
        if (appointment.getAttendanceCheckedInAt() != null) {
            return new AppointmentReminder(appointment, type, SKIPPED, "The patient has already checked in.");
        }
        PatientRecord patient = appointment.getPatient().getPatientRecord();
        if (!patient.isAppointmentRemindersEnabled()) {
            return new AppointmentReminder(appointment, type, SKIPPED, "The patient turned appointment reminders off.");
        }
        List<PatientDevice> targets = devices.findByPatientId(patient.getId());
        if (targets.isEmpty()) {
            return new AppointmentReminder(appointment, type, FAILED, "No device is registered for push notifications.");
        }
        Message message = message(appointment, type, now);
        int sent = 0;
        List<String> errors = new ArrayList<>();
        for (PatientDevice device : targets) {
            PushNotificationSender.Result result = sender.send(device.getFcmToken(), message.title(), message.body(), message.data());
            if (result.sent()) {
                sent++;
            } else {
                errors.add(result.error());
                if (result.tokenInvalid()) devices.delete(device);
            }
        }
        return sent > 0
                ? new AppointmentReminder(appointment, type, SENT, "Delivered to " + sent + " of " + targets.size() + " device(s).")
                : new AppointmentReminder(appointment, type, FAILED, String.join("; ", errors));
    }

    private static Message message(Appointment appointment, String type, Instant now) {
        Clinic clinic = appointment.getClinic();
        String time = appointment.getStartTime().format(TIME);
        // A day-before reminder sent late (the server was down at the 24-hour mark) can fall on the visit day.
        boolean today = appointment.getDate().equals(LocalDate.ofInstant(now, zoneOf(clinic)));
        String title = HOUR_BEFORE.equals(type) ? "Your appointment is in 1 hour"
                : today ? "Appointment today" : "Appointment tomorrow";
        String body = HOUR_BEFORE.equals(type)
                ? appointment.getDoctorName() + " at " + clinic.getName() + ", " + time + ". Please arrive 10 minutes early."
                : appointment.getDoctorName() + " at " + clinic.getName() + ", " + appointment.getDate().format(DATE) + " at " + time + ".";
        Map<String, String> data = new LinkedHashMap<>();
        data.put("type", "APPOINTMENT_REMINDER");
        data.put("reminderType", type);
        data.put("appointmentId", appointment.getId().toString());
        data.put("doctorName", appointment.getDoctorName());
        data.put("clinicName", clinic.getName());
        data.put("clinicAddress", clinic.getAddress() == null ? "" : clinic.getAddress());
        data.put("date", appointment.getDate().toString());
        data.put("startTime", appointment.getStartTime().toString());
        return new Message(title, body, data);
    }

    private static Instant startOf(Appointment appointment) {
        return ZonedDateTime.of(appointment.getDate(), appointment.getStartTime(), zoneOf(appointment.getClinic())).toInstant();
    }

    static ZoneId zoneOf(Clinic clinic) {
        String zone = clinic.getTimezone();
        return ZoneId.of(zone == null || zone.isBlank() ? "Asia/Kuala_Lumpur" : zone);
    }

    private record Message(String title, String body, Map<String, String> data) {}
}
