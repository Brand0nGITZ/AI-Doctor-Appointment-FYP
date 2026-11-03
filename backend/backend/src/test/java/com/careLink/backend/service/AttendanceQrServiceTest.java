package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AttendanceQrServiceTest {
    AppointmentRepository appointments = mock(AppointmentRepository.class);
    ClinicAccessService access = mock(ClinicAccessService.class);
    AttendanceQrService service = new AttendanceQrService(appointments, access, "test-attendance-secret", 30, 30);
    ClinicPrincipal principal = new ClinicPrincipal("admin-uid", "clinic@example.com");
    Clinic clinic = new Clinic("Clinic", "REG-QR", "+6012", "clinic@example.com", "Address", "City", "State",
            "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
    AppUser adminUser = new AppUser("admin-uid", "clinic@example.com", "Admin", "+6012");
    ClinicStaff admin;
    ClinicPatient patient;

    @BeforeEach
    void setup() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        admin = new ClinicStaff(adminUser, clinic);
        patient = new ClinicPatient(clinic, "PT-QR-1", "Patient One", "+60120000000", "900101-10-1001",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        when(access.verifiedAdminMembership(principal)).thenReturn(admin);
    }

    @Test
    void pendingAppointmentDoesNotExposeQrPayload() {
        Appointment appointment = appointment(LocalDate.now(), LocalTime.NOON, LocalTime.of(12, 30));
        var qr = service.patientQr(appointment);
        assertEquals("PENDING_APPROVAL", qr.state());
        assertNull(qr.payload());
    }

    @Test
    void approvalCreatesSignedQrThatIsRejectedBeforeAppointmentTime() {
        Appointment appointment = appointment(LocalDate.now().plusDays(1), LocalTime.NOON, LocalTime.of(12, 30));
        appointment.approve(adminUser);
        var qr = service.patientQr(appointment);
        when(appointments.findByIdAndClinicIdForUpdate(appointment.getId(), clinic.getId())).thenReturn(Optional.of(appointment));

        assertEquals("AVAILABLE", qr.state());
        assertNotNull(qr.payload());
        ApiException error = assertThrows(ApiException.class, () -> service.checkIn(principal, qr.payload()));
        assertEquals(409, error.getStatus().value());
        assertTrue(error.getMessage().contains("not active yet"));
    }

    @Test
    void qrWindowStartsThirtyMinutesBeforeAndEndsThirtyMinutesAfterSlot() {
        LocalDate date = LocalDate.now().plusDays(1);
        Appointment appointment = appointment(date, LocalTime.of(10, 0), LocalTime.of(10, 20));
        appointment.approve(adminUser);

        var qr = service.patientQr(appointment);

        assertEquals(date.atTime(9, 30).atZone(ZoneId.of("Asia/Kuala_Lumpur")).toInstant(), qr.validFrom());
        assertEquals(date.atTime(10, 50).atZone(ZoneId.of("Asia/Kuala_Lumpur")).toInstant(), qr.validUntil());
    }

    @Test
    void rejectsMalformedQrCode() {
        ApiException error = assertThrows(ApiException.class, () -> service.checkIn(principal, "not-a-carelink-code"));
        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("Invalid attendance QR"));
    }

    private Appointment appointment(LocalDate date, LocalTime start, LocalTime end) {
        return new Appointment(clinic, patient, null, null, "Dr. Lee", date, start, end,
                "ONLINE", "Consultation", 1, null);
    }
}
