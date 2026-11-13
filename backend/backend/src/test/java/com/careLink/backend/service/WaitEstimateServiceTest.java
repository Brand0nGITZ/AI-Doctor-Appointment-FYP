package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.WaitEstimateResponse;
import com.careLink.backend.entity.*;
import com.careLink.backend.repository.AppointmentRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class WaitEstimateServiceTest {
    static final Instant NOW = Instant.parse("2026-11-06T02:00:00Z");
    static final LocalDate TODAY = LocalDate.of(2026, 11, 6);

    AppointmentRepository appointments = mock(AppointmentRepository.class);
    WaitEstimateService service = new WaitEstimateService(appointments);
    Clinic clinic = new Clinic("KL Family Clinic", "REG-W", "+60312345678", "clinic@example.com", "1 Jalan Test",
            "Kuala Lumpur", "WP", "50000", List.of("General Practice"), "Description", "Mon-Fri", "credential.pdf");
    AppUser desk = new AppUser("admin-uid", "admin@example.com", "Admin Tan", "+6012");
    ClinicStaff doctor = new ClinicStaff(new AppUser("doc-uid", "doc@example.com", "Dr. Lee", "+6012"), clinic, "DOCTOR");
    List<Appointment> doctorsDay = new ArrayList<>();
    int queueNumber;

    @BeforeEach
    void doctorsQueue() {
        when(appointments.findByClinicIdAndDoctorStaffIdAndDateAndStatusInOrderByStartTimeAsc(
                any(), any(), any(), any())).thenReturn(doctorsDay);
    }

    Appointment booking(String source, String start, int minutes) {
        LocalTime startTime = LocalTime.parse(start);
        ClinicPatient patient = new ClinicPatient(clinic, "PT-" + ++queueNumber, "Patient", "+6019",
                "900101-10-" + (1000 + queueNumber), LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        Appointment appointment = new Appointment(clinic, patient, null, doctor, "Dr. Lee", TODAY, startTime,
                startTime.plusMinutes(minutes), source, "Fever", queueNumber, null);
        ReflectionTestUtils.setField(appointment, "status", "WAITING");
        doctorsDay.add(appointment);
        return appointment;
    }

    Appointment arrived(String start, int minutes) {
        Appointment appointment = booking("ONLINE", start, minutes);
        appointment.checkIn(desk, NOW.minus(Duration.ofMinutes(10)));
        return appointment;
    }

    void urgent(Appointment appointment) {
        AiConsultation triage = mock(AiConsultation.class);
        when(triage.getUrgencyLevel()).thenReturn("URGENT");
        appointment.linkTriage(triage);
    }

    void inConsultation(Appointment appointment, int minutesAgo) {
        ReflectionTestUtils.setField(appointment, "status", "IN_CONSULTATION");
        ReflectionTestUtils.setField(appointment, "consultationStartedAt", NOW.minus(Duration.ofMinutes(minutesAgo)));
    }

    @Test
    void noEstimateBeforeCheckIn() {
        assertNull(service.estimate(booking("ONLINE", "10:00", 15), NOW));
    }

    @Test
    void noEstimateOnceTheConsultationHasStarted() {
        Appointment patient = arrived("10:00", 15);
        inConsultation(patient, 1);

        assertNull(service.estimate(patient, NOW));
    }

    @Test
    void nobodyAheadMeansNoWait() {
        assertEquals(new WaitEstimateResponse(0, 0), service.estimate(arrived("10:00", 15), NOW));
    }

    @Test
    void countsArrivedEarlierPatientsAndTheTimeLeftWithTheCurrentOne() {
        inConsultation(arrived("09:30", 30), 12);
        arrived("10:00", 15);
        booking("WALK_IN", "10:15", 15);
        Appointment patient = arrived("10:30", 15);

        assertEquals(new WaitEstimateResponse(3, 50), service.estimate(patient, NOW));
    }

    @Test
    void leavesOutPatientsWhoHaveNotArrivedOrAreBookedLater() {
        booking("ONLINE", "09:30", 15);
        Appointment patient = arrived("10:00", 15);
        arrived("10:30", 15);

        assertEquals(new WaitEstimateResponse(0, 0), service.estimate(patient, NOW));
    }

    @Test
    void urgentPatientCountsAheadOfARoutinePatientWhateverTheTime() {
        Appointment patient = arrived("10:00", 15);
        urgent(arrived("11:00", 20));

        assertEquals(new WaitEstimateResponse(1, 20), service.estimate(patient, NOW));
    }

    @Test
    void urgentPatientOnlyWaitsForEarlierUrgentPatientsAndTheCurrentOne() {
        arrived("09:00", 15);
        urgent(arrived("09:30", 15));
        Appointment patient = arrived("10:00", 15);
        urgent(patient);

        assertEquals(new WaitEstimateResponse(1, 15), service.estimate(patient, NOW));
    }

    @Test
    void overrunningConsultationStillShowsAWait() {
        inConsultation(arrived("09:30", 15), 40);
        Appointment patient = arrived("10:00", 15);

        assertEquals(new WaitEstimateResponse(1, 5), service.estimate(patient, NOW));
    }

    @Test
    void overrunningConsultationStillAddsFiveMinutesToOthersAhead() {
        inConsultation(arrived("09:30", 20), 40);
        arrived("09:50", 20);
        Appointment patient = arrived("10:10", 20);

        assertEquals(new WaitEstimateResponse(2, 25), service.estimate(patient, NOW));
    }
}
