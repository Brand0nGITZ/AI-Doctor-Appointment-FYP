package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.careLink.backend.entity.*;
import com.careLink.backend.repository.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class AppointmentNoShowServiceTest {
    private static final LocalDate DAY = LocalDate.of(2031, 3, 10);
    private static final LocalTime START = LocalTime.of(8, 0);
    private static final LocalTime END = LocalTime.of(8, 20);

    @Autowired AppointmentNoShowService service;
    @Autowired AppointmentRepository appointments;
    @Autowired ClinicRepository clinics;
    @Autowired ClinicPatientRepository patients;
    @Autowired AppUserRepository users;

    private Clinic clinic;
    private ClinicPatient patient;
    private AppUser admin;

    @BeforeEach
    void setup() {
        String id = UUID.randomUUID().toString();
        clinic = clinics.save(new Clinic("No Show Clinic", id, "+60123456789", id + "@example.com", "Address", "City", "State",
                "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf"));
        patient = patients.save(new ClinicPatient(clinic, "PT-" + id, "Patient", "+60120000000", "900101-10-1001",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null));
        admin = users.save(new AppUser(id, id + "@example.com", "Admin", "+6012"));
    }

    private Appointment booking(LocalDate date, String source) {
        return new Appointment(clinic, patient, null, null, "Dr. Lee", date, START, END, source, "Consultation", 1, null);
    }

    private Appointment approved(LocalDate date) {
        Appointment appointment = booking(date, "ONLINE");
        appointment.approve(admin);
        return appointments.save(appointment);
    }

    private String statusOf(Appointment appointment) {
        return appointments.findById(appointment.getId()).orElseThrow().getStatus();
    }

    private void sweepAt(LocalDate date, LocalTime time) {
        service.markMissedAppointments(LocalDateTime.of(date, time));
    }

    @Test
    void aBookingStaysOpenUntilItsSlotEndsAndBecomesANoShowAfter() {
        Appointment appointment = approved(DAY);

        sweepAt(DAY, LocalTime.of(8, 10));
        assertEquals("WAITING", statusOf(appointment));
        sweepAt(DAY, END);
        assertEquals("WAITING", statusOf(appointment));

        sweepAt(DAY, LocalTime.of(8, 20, 1));
        assertEquals("NO_SHOW", statusOf(appointment));
    }

    @Test
    void aBookingFromAnEarlierDayIsANoShowEvenIfTheTimeOfDayIsEarlier() {
        Appointment appointment = approved(DAY.minusDays(1));

        sweepAt(DAY, LocalTime.of(0, 5));

        assertEquals("NO_SHOW", statusOf(appointment));
    }

    @Test
    void aFutureBookingIsLeftAlone() {
        Appointment appointment = approved(DAY.plusDays(1));

        sweepAt(DAY, LocalTime.of(23, 0));

        assertEquals("WAITING", statusOf(appointment));
    }

    @Test
    void aPatientWhoCheckedInIsNeverANoShow() {
        Appointment appointment = booking(DAY, "ONLINE");
        appointment.approve(admin);
        appointment.checkIn(admin, Instant.now());
        appointments.save(appointment);

        sweepAt(DAY, LocalTime.of(9, 0));

        assertEquals("WAITING", statusOf(appointment));
    }

    @Test
    void aConsultationInProgressIsNeverANoShow() {
        Appointment appointment = booking(DAY, "ONLINE");
        appointment.approve(admin);
        appointment.checkIn(admin, Instant.now());
        appointment.startConsultation();
        appointments.save(appointment);

        sweepAt(DAY, LocalTime.of(9, 0));

        assertEquals("IN_CONSULTATION", statusOf(appointment));
    }

    @Test
    void walkInsAndUnapprovedRequestsAreLeftAlone() {
        Appointment walkIn = appointments.save(booking(DAY, "WALK_IN"));
        // A request made before instant booking, never approved, so it never had a QR to check in with.
        Appointment request = booking(DAY, "ONLINE");
        org.springframework.test.util.ReflectionTestUtils.setField(request, "status", "PENDING_REVIEW");
        org.springframework.test.util.ReflectionTestUtils.setField(request, "attendanceQrIssuedAt", null);
        Appointment pending = appointments.save(request);

        sweepAt(DAY, LocalTime.of(9, 0));

        assertEquals("WAITING", statusOf(walkIn));
        assertEquals("PENDING_REVIEW", statusOf(pending));
    }
}
