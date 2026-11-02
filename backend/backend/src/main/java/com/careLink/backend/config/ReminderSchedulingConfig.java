package com.careLink.backend.config;

import com.careLink.backend.service.AppointmentReminderService;
import java.time.Instant;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Checks for due appointment reminders every minute. Disabled in tests with carelink.reminders.enabled=false. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "carelink.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class ReminderSchedulingConfig {
    private final AppointmentReminderService reminders;

    public ReminderSchedulingConfig(AppointmentReminderService reminders) { this.reminders = reminders; }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    void sendDueReminders() {
        reminders.sendDueReminders(Instant.now());
    }
}
