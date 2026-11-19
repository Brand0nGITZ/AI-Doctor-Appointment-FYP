package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.WalkInRequest;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class AppointmentServiceTest {
    static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    static final LocalDate TODAY = LocalDate.of(2026, 11, 19); // a Thursday
    static final ClinicPrincipal DESK = new ClinicPrincipal("uid", "clinic@example.com");
    static final String WEEK = "Monday: 09:00-18:00; Tuesday: 09:00-18:00; Wednesday: 09:00-18:00; Thursday: 09:00-18:00; "
            + "Friday: 09:00-18:00; Saturday: 09:00-13:00; Sunday: Closed";

    final AppointmentRepository appointments = mock(AppointmentRepository.class);
    final AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
    final ClinicPatientRepository patients = mock(ClinicPatientRepository.class);
    final PatientRecordRepository patientRecords = mock(PatientRecordRepository.class);
    final ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
    final ClinicScheduleExceptionRepository exceptions = mock(ClinicScheduleExceptionRepository.class);
    final Clinic clinic = new Clinic("Clinic", "REG-WALKIN", "+6012", "clinic@example.com", "Address", "City", "State",
            "50000", List.of("General Practice"), null, WEEK, "credential.pdf");
    final AppUser deskUser = new AppUser("uid", "clinic@example.com", "Admin", "+6012");

    AppointmentServiceTest() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        clinic.updateBreakHours("Thursday: 13:00-14:00");
        when(staff.findByUserFirebaseUid("uid")).thenReturn(Optional.of(new ClinicStaff(deskUser, clinic)));
        when(exceptions.findByClinicIdAndDate(any(), any())).thenReturn(Optional.empty());
        when(patients.findByClinicIdAndIcNumber(any(), anyString())).thenReturn(Optional.empty());
        when(patients.save(any(ClinicPatient.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(patientRecords.findByIcNumber(anyString())).thenReturn(Optional.empty());
        when(patientRecords.save(any(PatientRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(appointments.save(any(Appointment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(appointments.maxQueueNumber(any(), eq(TODAY))).thenReturn(3);
    }

    AppointmentService serviceAt(int hour, int minute) {
        Clock clock = Clock.fixed(ZonedDateTime.of(TODAY, LocalTime.of(hour, minute), CLINIC_ZONE).toInstant(), CLINIC_ZONE);
        return new AppointmentService(appointments, slots, patients, patientRecords, staff, mock(ApplicationEventPublisher.class),
                exceptions, clock);
    }

    Appointment waitingWalkIn(String doctor, LocalTime start) {
        ClinicPatient other = new ClinicPatient(clinic, "PT-2", "Ahmad", "+60111111111", "850506-10-5511",
                LocalDate.of(1985, 5, 6), "MALE", null, null);
        return new Appointment(clinic, other, null, null, doctor, TODAY, start, start.plusMinutes(20), "WALK_IN", "Cough", 1, null);
    }

    @Test
    void aWalkInJoinsTheSoonestDoctorsQueueEvenWhenTheDayHasNoSlots() {
        when(appointments.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(any(), eq(TODAY), eq(TODAY)))
                .thenReturn(List.of(waitingWalkIn("Dr. Aisha Rahman", LocalTime.of(14, 0))));
        when(slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(any(), eq(TODAY), eq(TODAY))).thenReturn(List.of());
        AppointmentService service = serviceAt(14, 5);

        var options = service.options(DESK);
        assertTrue(options.open());
        var aisha = options.doctors().stream().filter(item -> item.doctorName().equals("Dr. Aisha Rahman")).findFirst().orElseThrow();
        assertEquals(LocalTime.of(14, 25), aisha.estimatedStart(), "after the walk-in already waiting");
        assertEquals(1, aisha.patientsAhead());
        assertEquals("Dr. Daniel Lee", options.recommendedDoctor(), "free now, so seen first");

        var result = service.registerWalkIn(DESK, new WalkInRequest("Siti Aminah", "+60123456789", "900312-14-1002",
                "FEMALE", "", ""));

        assertEquals("Dr. Daniel Lee", result.doctorName());
        assertEquals(LocalTime.of(14, 5), result.startTime());
        assertEquals("WALK_IN", result.bookingSource());
        assertEquals(4, result.queueNumber());
        var saved = org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointments).save(saved.capture());
        assertNotNull(saved.getValue().getAttendanceCheckedInAt(), "a walk-in is checked in when registered");
        assertNull(saved.getValue().getSlot());
        var patient = org.mockito.ArgumentCaptor.forClass(ClinicPatient.class);
        verify(patients).save(patient.capture());
        assertEquals(LocalDate.of(1990, 3, 12), patient.getValue().getDateOfBirth(), "from the IC number");
    }

    @Test
    void aChosenDoctorsQueueIsUsedAndTheOpenSlotDuringThatTimeIsClosed() {
        when(appointments.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(any(), eq(TODAY), eq(TODAY)))
                .thenReturn(List.of(waitingWalkIn("Dr. Aisha Rahman", LocalTime.of(14, 0))));
        AppointmentSlot open = new AppointmentSlot(clinic, TODAY, LocalTime.of(14, 30), LocalTime.of(14, 50), "Dr. Aisha Rahman", 1,
                "Consultation", true);
        when(slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(any(), eq(TODAY), eq(TODAY))).thenReturn(List.of(open));

        var result = serviceAt(14, 5).registerWalkIn(DESK, new WalkInRequest("Siti Aminah", "+60123456789", "900312-14-1002",
                "FEMALE", "Fever", "Dr. Aisha Rahman"));

        assertEquals("Dr. Aisha Rahman", result.doctorName());
        assertEquals(LocalTime.of(14, 25), result.startTime());
        assertEquals(1, open.getBookedCount(), "online patients can no longer book over the walk-in");
    }

    @Test
    void noWalkInsOnceTheClinicHasClosed() {
        AppointmentService service = serviceAt(18, 30);
        var options = service.options(DESK);
        assertFalse(options.open());
        assertEquals("The clinic closed at 6:00 PM today, so walk-ins cannot be registered.", options.message());
        var error = assertThrows(ApiException.class, () -> service.registerWalkIn(DESK,
                new WalkInRequest("Siti Aminah", "+60123456789", "900312-14-1002", "FEMALE", "", "")));
        assertEquals(options.message(), error.getMessage());
        verify(appointments, never()).save(any(Appointment.class));
    }

    @Test
    void anIcWhoseFirstSixDigitsAreNotADateIsRefused() {
        var error = assertThrows(ApiException.class, () -> serviceAt(10, 0).registerWalkIn(DESK,
                new WalkInRequest("Siti Aminah", "+60123456789", "991345-14-1002", "FEMALE", "", "")));
        assertEquals("The first six digits of the IC number are not a valid date of birth.", error.getMessage());
    }

    @Test
    void rejectingABookingAlertsThePatient() {
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        AppointmentService service = new AppointmentService(appointments, slots, patients, patientRecords, staff, events, exceptions);
        ClinicPatient patient = new ClinicPatient(clinic, "PT-1", "Siti Aminah", "+60123456789", "900101-14-1001",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        patient.linkPatientRecord(new PatientRecord("900101-14-1001", LocalDate.of(1990, 1, 1), "FEMALE", null, null));
        Appointment appointment = new Appointment(clinic, patient, null, null, "Dr. Lee", LocalDate.now().plusDays(1),
                LocalTime.of(14, 30), LocalTime.of(15, 0), "ONLINE", "Headache", 1, null);
        when(appointments.findByIdAndClinicId(appointment.getId(), clinic.getId())).thenReturn(Optional.of(appointment));

        service.cancelByClinic(DESK, appointment.getId(), "Doctor unavailable", "The doctor is away today.");

        verify(events).publishEvent(any(AppointmentDecisionAlerts.Alert.class));
    }
}
