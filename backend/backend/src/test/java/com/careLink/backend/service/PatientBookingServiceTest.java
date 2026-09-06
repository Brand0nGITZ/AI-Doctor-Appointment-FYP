package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.PatientBookingRequest;
import com.careLink.backend.entity.*;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PatientBookingServiceTest {
    AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
    AppointmentRepository appointments = mock(AppointmentRepository.class);
    PatientRecordRepository patientRecords = mock(PatientRecordRepository.class);
    ClinicPatientRepository clinicPatients = mock(ClinicPatientRepository.class);
    PatientBookingService service = new PatientBookingService(slots, appointments, patientRecords, clinicPatients);
    ClinicPrincipal principal = new ClinicPrincipal("patient-uid", "patient@example.com");
    PatientRecord patientRecord = mock(PatientRecord.class);
    AppUser appUser = mock(AppUser.class);

    @BeforeEach
    void activePatient() {
        when(patientRecords.findByAppUserFirebaseUid("patient-uid")).thenReturn(Optional.of(patientRecord));
        when(patientRecord.getId()).thenReturn(21L);
        when(patientRecord.getIcNumber()).thenReturn("900101-14-1001");
        when(patientRecord.getAccountStatus()).thenReturn("ACTIVE");
        when(patientRecord.getAppUser()).thenReturn(appUser);
        when(appUser.isActive()).thenReturn(true);
        when(appUser.getFullName()).thenReturn("Alicia Tan");
        when(appUser.getPhone()).thenReturn("+60123456789");
    }

    @Test
    void listsOnlyClinicsReturnedByAvailablePublishedSlots() {
        Clinic clinic = verifiedClinic();
        LocalDate date = LocalDate.now().plusDays(2);
        AppointmentSlot slot = new AppointmentSlot(clinic, date, LocalTime.of(9, 0), LocalTime.of(9, 30),
                "Dr. Clinic", 2, "General consultation", true);
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(List.of(slot));

        var result = service.clinics(principal, date, date.plusDays(7));

        assertEquals(1, result.size());
        assertEquals(clinic.getId(), result.getFirst().id());
        assertEquals("Clinic-created", result.getFirst().name());
        assertEquals(1, result.getFirst().availableSlotCount());
    }

    @Test
    void booksTheSelectedClinicSlotForTheSignedInPatient() {
        Clinic clinic = verifiedClinic();
        LocalDate date = LocalDate.now().plusDays(2);
        AppointmentSlot slot = new AppointmentSlot(clinic, date, LocalTime.of(9, 0), LocalTime.of(9, 30),
                "Dr. Clinic", 2, "General consultation", true);
        when(slots.findByIdForBooking(slot.getId())).thenReturn(Optional.of(slot));
        when(clinicPatients.findByClinicIdAndIcNumber(clinic.getId(), "900101-14-1001"))
                .thenReturn(Optional.empty());
        when(clinicPatients.save(any(ClinicPatient.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(appointments.hasPatientRecordOverlap(eq(21L), eq(date), any(), any())).thenReturn(false);
        when(appointments.maxQueueNumber(clinic.getId(), date)).thenReturn(2);
        when(appointments.save(any(Appointment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.book(principal, new PatientBookingRequest(slot.getId(), "Persistent cough"));

        assertEquals(clinic.getId(), result.clinicId());
        assertEquals(slot.getId(), result.slotId());
        assertEquals("ONLINE", captureAppointment().getBookingSource());
        assertEquals(1, slot.getBookedCount());
    }

    @Test
    void cancellingOwnedOnlineAppointmentReleasesItsSlot() {
        Clinic clinic = verifiedClinic();
        AppointmentSlot slot = new AppointmentSlot(clinic, LocalDate.now().plusDays(2), LocalTime.of(9, 0),
                LocalTime.of(9, 30), "Dr. Clinic", 1, "General consultation", true);
        slot.book();
        ClinicPatient clinicPatient = mock(ClinicPatient.class);
        Appointment appointment = new Appointment(clinic, clinicPatient, slot, "Dr. Clinic", slot.getDate(),
                slot.getStartTime(), slot.getEndTime(), "ONLINE", "Persistent cough", 1, null);
        when(appointments.findPatientAppointmentForUpdate(appointment.getId(), "patient-uid"))
                .thenReturn(Optional.of(appointment));
        when(slots.findByIdForBooking(slot.getId())).thenReturn(Optional.of(slot));

        var result = service.cancel(principal, appointment.getId());

        assertEquals("CANCELLED", result.status());
        assertEquals("CANCELLED", appointment.getStatus());
        assertEquals(0, slot.getBookedCount());
    }

    private Appointment captureAppointment() {
        var captor = org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointments).save(captor.capture());
        return captor.getValue();
    }

    private Clinic verifiedClinic() {
        Clinic clinic = new Clinic("Clinic-created", "REG-" + UUID.randomUUID(), "+6012", "clinic@example.com",
                "Address", "Kuala Lumpur", "Kuala Lumpur", "50000", List.of("General Practice"),
                "Description", "Mon-Fri", "credential.pdf");
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        return clinic;
    }
}
