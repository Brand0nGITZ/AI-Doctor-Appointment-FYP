package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.WalkInOptionsResponse;
import com.careLink.backend.dto.WalkInRequest;
import com.careLink.backend.entity.*;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class AppointmentServiceTest {
    @Test
    void listsTheAvailableDoctorFirstWithFifteenMinuteTimes() {
        AppointmentRepository appointments = mock(AppointmentRepository.class);
        AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
        ClinicPatientRepository patients = mock(ClinicPatientRepository.class);
        PatientRecordRepository patientRecords = mock(PatientRecordRepository.class);
        ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
        AppointmentService service = new AppointmentService(appointments, slots, patients, patientRecords, staff, mock(ApplicationEventPublisher.class));
        LocalDate date = LocalDate.of(2026, 9, 6);
        Clinic clinic = new Clinic("Clinic", "REG-QUEUE", "+6012", "clinic@example.com", "Address", "City", "State",
                "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        AppUser user = new AppUser("uid", "clinic@example.com", "Admin", "+6012");
        when(staff.findByUserFirebaseUid("uid")).thenReturn(Optional.of(new ClinicStaff(user, clinic)));
        when(slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), date, date)).thenReturn(List.of(
                new AppointmentSlot(clinic, date, LocalTime.of(12, 15), LocalTime.of(12, 30),
                        "Dr. Aisha Rahman", 1, "Walk-in consultation", true)));
        when(appointments.hasDoctorOverlap(any(), any(), anyString(), any(), any())).thenReturn(false);

        WalkInOptionsResponse result = service.options(new ClinicPrincipal("uid", "clinic@example.com"), date, LocalTime.NOON);

        assertEquals("Dr. Aisha Rahman", result.doctors().get(0).doctorName());
        assertTrue(result.doctors().get(0).available());
        assertEquals(LocalTime.NOON, result.doctors().get(0).availableTimes().get(0).startTime());
        assertNull(result.doctors().get(0).availableTimes().get(0).slotId());
        assertEquals(15, result.defaultDurationMinutes());
    }

    @Test
    void offersAFreeDoctorEvenWithoutAPublishedOnlineSlot() {
        AppointmentRepository appointments = mock(AppointmentRepository.class);
        AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
        ClinicPatientRepository patients = mock(ClinicPatientRepository.class);
        PatientRecordRepository patientRecords = mock(PatientRecordRepository.class);
        ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
        AppointmentService service = new AppointmentService(appointments, slots, patients, patientRecords, staff, mock(ApplicationEventPublisher.class));
        LocalDate date = LocalDate.of(2026, 9, 6);
        Clinic clinic = new Clinic("Clinic", "REG-NO-SLOT", "+6012", "clinic@example.com", "Address", "City", "State",
                "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        AppUser user = new AppUser("uid", "clinic@example.com", "Admin", "+6012");
        when(staff.findByUserFirebaseUid("uid")).thenReturn(Optional.of(new ClinicStaff(user, clinic)));
        when(slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(clinic.getId(), date, date)).thenReturn(List.of());
        when(appointments.hasDoctorOverlap(any(), any(), anyString(), any(), any()))
                .thenAnswer(invocation -> !"Dr. Nur Izzati".equals(invocation.getArgument(2)));

        WalkInOptionsResponse result = service.options(new ClinicPrincipal("uid", "clinic@example.com"), date, LocalTime.of(14, 0));

        assertEquals("Dr. Nur Izzati", result.doctors().get(0).doctorName());
        assertTrue(result.doctors().get(0).available());
        assertEquals(LocalTime.of(14, 0), result.doctors().get(0).availableTimes().get(0).startTime());
        assertNull(result.doctors().get(0).availableTimes().get(0).slotId());
        assertFalse(result.doctors().get(1).available());
        assertFalse(result.doctors().get(2).available());
    }

    @Test
    void registersWalkInInTheSharedQueueAndBooksTheSlot() {
        AppointmentRepository appointments = mock(AppointmentRepository.class);
        AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
        ClinicPatientRepository patients = mock(ClinicPatientRepository.class);
        PatientRecordRepository patientRecords = mock(PatientRecordRepository.class);
        ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
        AppointmentService service = new AppointmentService(appointments, slots, patients, patientRecords, staff, mock(ApplicationEventPublisher.class));
        LocalDate date = LocalDate.of(2026, 9, 6);
        Clinic clinic = new Clinic("Clinic", "REG-WALKIN", "+6012", "clinic@example.com", "Address", "City", "State",
                "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        AppUser user = new AppUser("uid", "clinic@example.com", "Admin", "+6012");
        AppointmentSlot slot = new AppointmentSlot(clinic, date, LocalTime.of(12, 15), LocalTime.of(12, 30),
                "Dr. Aisha Rahman", 1, "Walk-in consultation", true);
        when(staff.findByUserFirebaseUid("uid")).thenReturn(Optional.of(new ClinicStaff(user, clinic)));
        when(slots.findByIdAndClinicId(slot.getId(), clinic.getId())).thenReturn(Optional.of(slot));
        when(patients.findByClinicIdAndIcNumber(clinic.getId(), "900101-14-1001")).thenReturn(Optional.empty());
        when(patients.save(any(ClinicPatient.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(patientRecords.findByIcNumber("900101-14-1001")).thenReturn(Optional.empty());
        when(patientRecords.save(any(PatientRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(appointments.maxQueueNumber(clinic.getId(), date)).thenReturn(3);
        when(appointments.hasDoctorOverlap(any(), any(), anyString(), any(), any())).thenReturn(false);
        when(appointments.save(any(Appointment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        WalkInRequest request = new WalkInRequest("Siti Aminah", "+60123456789", "900101-14-1001",
                LocalDate.of(1990, 1, 1), "FEMALE", "+60198765432", "None", date, LocalTime.NOON,
                "Headache", "Dr. Aisha Rahman", slot.getId(), LocalTime.of(12, 15));

        var result = service.registerWalkIn(new ClinicPrincipal("uid", "clinic@example.com"), request);

        assertEquals("WALK_IN", result.bookingSource());
        assertEquals(4, result.queueNumber());
        assertEquals(LocalTime.of(12, 30), result.endTime());
        assertEquals(1, slot.getBookedCount());
    }

    @Test
    void rejectsAnOverlappingAppointmentForTheSamePatient() {
        AppointmentRepository appointments = mock(AppointmentRepository.class);
        AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
        ClinicPatientRepository patients = mock(ClinicPatientRepository.class);
        PatientRecordRepository patientRecords = mock(PatientRecordRepository.class);
        ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
        AppointmentService service = new AppointmentService(appointments, slots, patients, patientRecords, staff, mock(ApplicationEventPublisher.class));
        LocalDate date = LocalDate.of(2026, 9, 6);
        Clinic clinic = new Clinic("Clinic", "REG-DUPLICATE", "+6012", "clinic@example.com", "Address", "City", "State",
                "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        AppUser user = new AppUser("uid", "clinic@example.com", "Admin", "+6012");
        ClinicPatient patient = new ClinicPatient(clinic, "PT-1", "Siti Aminah", "+60123456789", "900101-14-1001",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        PatientRecord patientRecord = new PatientRecord("900101-14-1001", LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        when(staff.findByUserFirebaseUid("uid")).thenReturn(Optional.of(new ClinicStaff(user, clinic)));
        when(appointments.hasDoctorOverlap(any(), any(), anyString(), any(), any())).thenReturn(false);
        when(patientRecords.findByIcNumber("900101-14-1001")).thenReturn(Optional.of(patientRecord));
        when(patientRecords.save(patientRecord)).thenReturn(patientRecord);
        when(patients.findByClinicIdAndIcNumber(clinic.getId(), "900101-14-1001")).thenReturn(Optional.of(patient));
        when(patients.save(patient)).thenReturn(patient);
        when(appointments.hasPatientOverlap(clinic.getId(), patient.getId(), date, LocalTime.NOON, LocalTime.of(12, 15)))
                .thenReturn(true);
        WalkInRequest request = new WalkInRequest("Siti Aminah", "+60123456789", "900101-14-1001",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null, date, LocalTime.NOON,
                "Headache", "Dr. Daniel Lee", null, LocalTime.NOON);

        var error = assertThrows(com.careLink.backend.exception.ApiException.class,
                () -> service.registerWalkIn(new ClinicPrincipal("uid", "clinic@example.com"), request));

        assertEquals("This patient already has an appointment during the selected time.", error.getMessage());
        verify(appointments, never()).save(any(Appointment.class));
    }

    @Test
    void rejectingABookingAlertsThePatient() {
        AppointmentRepository appointments = mock(AppointmentRepository.class);
        ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        AppointmentService service = new AppointmentService(appointments, mock(AppointmentSlotRepository.class),
                mock(ClinicPatientRepository.class), mock(PatientRecordRepository.class), staff, events);
        Clinic clinic = new Clinic("Clinic", "REG-ALERT", "+6012", "clinic@example.com", "Address", "City", "State",
                "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        AppUser user = new AppUser("uid", "clinic@example.com", "Admin", "+6012");
        ClinicPatient patient = new ClinicPatient(clinic, "PT-1", "Siti Aminah", "+60123456789", "900101-14-1001",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        patient.linkPatientRecord(new PatientRecord("900101-14-1001", LocalDate.of(1990, 1, 1), "FEMALE", null, null));
        Appointment appointment = new Appointment(clinic, patient, null, null, "Dr. Lee", LocalDate.of(2026, 11, 9),
                LocalTime.of(14, 30), LocalTime.of(15, 0), "ONLINE", "Headache", 1, null);
        when(staff.findByUserFirebaseUid("uid")).thenReturn(Optional.of(new ClinicStaff(user, clinic)));
        when(appointments.findByIdAndClinicId(appointment.getId(), clinic.getId())).thenReturn(Optional.of(appointment));

        service.reject(new ClinicPrincipal("uid", "clinic@example.com"), appointment.getId(), "Doctor unavailable");

        verify(events).publishEvent(any(AppointmentDecisionAlerts.Alert.class));
    }
}
