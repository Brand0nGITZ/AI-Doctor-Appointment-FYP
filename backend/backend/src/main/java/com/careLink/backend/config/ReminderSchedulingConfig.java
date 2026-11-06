package com.careLink.backend.config;

import com.careLink.backend.service.AppointmentNoShowService;
import com.careLink.backend.service.AppointmentReminderService;
import com.careLink.backend.service.MedicationReminderService;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Every minute, sends due appointment and medication reminders and closes missed appointments. Disabled in tests with carelink.reminders.enabled=false. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "carelink.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class ReminderSchedulingConfig {
    private final AppointmentReminderService reminders;
    private final MedicationReminderService medicationReminders;
    private final AppointmentNoShowService noShows;

    public ReminderSchedulingConfig(AppointmentReminderService reminders, MedicationReminderService medicationReminders,
                                    AppointmentNoShowService noShows) {
        this.reminders = reminders;
        this.medicationReminders = medicationReminders;
        this.noShows = noShows;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    void sendDueReminders() {
        reminders.sendDueReminders(Instant.now());
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    void sendDueMedicationReminders() {
        medicationReminders.sendDueReminders(Instant.now());
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    void markMissedAppointments() {
        noShows.markMissedAppointments(LocalDateTime.now(ZoneId.of("Asia/Kuala_Lumpur")));
    }
}
