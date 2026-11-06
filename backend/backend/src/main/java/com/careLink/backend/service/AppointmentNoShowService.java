package com.careLink.backend.service;

import com.careLink.backend.repository.AppointmentRepository;
import java.time.Instant;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Closes approved online bookings once their slot has ended without an attendance check-in. */
@Service
public class AppointmentNoShowService {
    private static final Logger log = LoggerFactory.getLogger(AppointmentNoShowService.class);
    private final AppointmentRepository appointments;

    public AppointmentNoShowService(AppointmentRepository appointments) {
        this.appointments = appointments;
    }

    /** @param clinicNow the current date and time in the clinic's time zone */
    @Transactional
    public int markMissedAppointments(LocalDateTime clinicNow) {
        int marked = appointments.markMissedAsNoShow(clinicNow.toLocalDate(), clinicNow.toLocalTime(), Instant.now());
        if (marked > 0) log.info("Marked {} missed appointment(s) as no-show.", marked);
        return marked;
    }
}
