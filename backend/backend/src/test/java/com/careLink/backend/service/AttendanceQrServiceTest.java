package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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
import org.springframework.test.util.ReflectionTestUtils;

class AttendanceQrServiceTest {
    AppointmentRepository appointments = mock(AppointmentRepository.class);
    ClinicAccessService access = mock(ClinicAccessService.class);
    AttendanceQrService service = new AttendanceQrService(appointments, access, "test-attendance-secret", 30);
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
        Appointment appointment = legacyRequest(LocalDate.now(), LocalTime.NOON, LocalTime.of(12, 30));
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

    private String manualCode(Appointment appointment) {
        return "CL-" + appointment.getId().toString().substring(0, 8).toUpperCase();
    }

    private void manualCodeFinds(Appointment... matches) {
        when(appointments.findByClinicIdAndIdPrefixForUpdate(eq(clinic.getId()), anyString())).thenReturn(List.of(matches));
    }

    /** An approved appointment whose check-in window is open right now. */
    private Appointment dueNow() {
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Kuala_Lumpur"));
        Appointment appointment = new Appointment(clinic, patient, null, null, "Dr. Lee", now.toLocalDate(), now.toLocalTime(),
                LocalTime.MAX, "ONLINE", "Consultation", 1, null);
        appointment.approve(adminUser);
        return appointment;
    }

    @Test
    void theReferenceShownInThePatientAppChecksThePatientIn() {
        Appointment appointment = dueNow();
        manualCodeFinds(appointment);

        var result = service.checkIn(principal, "  " + manualCode(appointment).toLowerCase() + " ");

        assertEquals(appointment.getId(), result.appointmentId());
        assertNotNull(appointment.getAttendanceCheckedInAt());
        verify(appointments).findByClinicIdAndIdPrefixForUpdate(clinic.getId(),
                appointment.getId().toString().substring(0, 8) + "%");
    }

    @Test
    void manualCodeFromAnotherClinicOrUnknownIsRejected() {
        manualCodeFinds();
        ApiException error = assertThrows(ApiException.class, () -> service.checkIn(principal, "CL-1A2B3C4D"));
        assertEquals(400, error.getStatus().value());
    }

    @Test
    void manualCodeCannotCheckInAnUnapprovedAppointment() {
        Appointment appointment = legacyRequest(LocalDate.now(), LocalTime.NOON, LocalTime.of(12, 30));
        manualCodeFinds(appointment);
        ApiException error = assertThrows(ApiException.class, () -> service.checkIn(principal, manualCode(appointment)));
        assertEquals(409, error.getStatus().value());
        assertNull(appointment.getAttendanceCheckedInAt());
    }

    @Test
    void manualCodeIsStillLimitedToTheCheckInWindow() {
        Appointment appointment = appointment(LocalDate.now().plusDays(1), LocalTime.NOON, LocalTime.of(12, 30));
        appointment.approve(adminUser);
        manualCodeFinds(appointment);
        ApiException error = assertThrows(ApiException.class, () -> service.checkIn(principal, manualCode(appointment)));
        assertTrue(error.getMessage().contains("not active yet"));
        assertNull(appointment.getAttendanceCheckedInAt());
    }

    @Test
    void ambiguousManualCodeNeverPicksAnAppointment() {
        Appointment first = dueNow();
        Appointment second = dueNow();
        manualCodeFinds(first, second);
        ApiException error = assertThrows(ApiException.class, () -> service.checkIn(principal, "CL-1A2B3C4D"));
        assertEquals(409, error.getStatus().value());
        assertNull(first.getAttendanceCheckedInAt());
        assertNull(second.getAttendanceCheckedInAt());
    }

    @Test
    void aCheckedInPatientCannotBeCheckedInTwiceWithTheManualCode() {
        Appointment appointment = dueNow();
        manualCodeFinds(appointment);
        service.checkIn(principal, manualCode(appointment));
        ApiException error = assertThrows(ApiException.class, () -> service.checkIn(principal, manualCode(appointment)));
        assertEquals(409, error.getStatus().value());
    }

    @Test
    void qrWindowStartsThirtyMinutesBeforeAndEndsWhenTheSlotEnds() {
        LocalDate date = LocalDate.now().plusDays(1);
        Appointment appointment = appointment(date, LocalTime.of(10, 0), LocalTime.of(10, 20));
        appointment.approve(adminUser);

        var qr = service.patientQr(appointment);

        assertEquals(date.atTime(9, 30).atZone(ZoneId.of("Asia/Kuala_Lumpur")).toInstant(), qr.validFrom());
        assertEquals(date.atTime(10, 20).atZone(ZoneId.of("Asia/Kuala_Lumpur")).toInstant(), qr.validUntil());
    }

    @Test
    void checkInIsRefusedOnceTheSlotHasEnded() {
        Appointment appointment = appointment(LocalDate.now(ZoneId.of("Asia/Kuala_Lumpur")).minusDays(1), LocalTime.of(8, 0), LocalTime.of(8, 20));
        appointment.approve(adminUser);
        manualCodeFinds(appointment);

        ApiException error = assertThrows(ApiException.class, () -> service.checkIn(principal, manualCode(appointment)));

        assertEquals(410, error.getStatus().value());
        assertNull(appointment.getAttendanceCheckedInAt());
    }

    @Test
    void aNoShowCannotBeCheckedInAndItsQrIsExpired() {
        Appointment appointment = appointment(LocalDate.now(ZoneId.of("Asia/Kuala_Lumpur")).minusDays(1), LocalTime.of(8, 0), LocalTime.of(8, 20));
        appointment.approve(adminUser);
        ReflectionTestUtils.setField(appointment, "status", "NO_SHOW");
        manualCodeFinds(appointment);

        ApiException error = assertThrows(ApiException.class, () -> service.checkIn(principal, manualCode(appointment)));

        assertTrue(error.getMessage().contains("no-show"));
        assertEquals("EXPIRED", service.patientQr(appointment).state());
    }

    @Test
    void rejectsMalformedQrCode() {
        ApiException error = assertThrows(ApiException.class, () -> service.checkIn(principal, "not-a-carelink-code"));
        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("Invalid attendance QR"));
    }

    /** A request made before instant booking, still waiting for the clinic, so it has no QR yet. */
    private Appointment legacyRequest(LocalDate date, LocalTime start, LocalTime end) {
        Appointment appointment = appointment(date, start, end);
        ReflectionTestUtils.setField(appointment, "status", "PENDING_REVIEW");
        ReflectionTestUtils.setField(appointment, "attendanceQrIssuedAt", null);
        return appointment;
    }

    @Test
    void aNewBookingHasItsQrStraightAwayWithReadableDetails() {
        Appointment appointment = appointment(LocalDate.now().plusDays(1), LocalTime.NOON, LocalTime.of(12, 20));

        var qr = service.patientQr(appointment);

        assertEquals("AVAILABLE", qr.state());
        assertEquals("Patient One", qr.patientName());
        assertEquals("Clinic", qr.clinicName());
        assertEquals(qr.payload().substring(qr.payload().lastIndexOf('|') + 1), qr.verificationHash());
        assertEquals(43, qr.verificationHash().length(), "A base64url HMAC-SHA256 signature is 43 characters.");
    }

    @Test
    void theFrontDeskSeesTheSameHashAsThePatientsQr() {
        Appointment appointment = dueNow();
        String patientHash = service.patientQr(appointment).verificationHash();
        manualCodeFinds(appointment);

        var result = service.checkIn(principal, manualCode(appointment));

        assertEquals("Clinic", result.clinicName());
        assertEquals("Patient One", result.patientName());
        assertEquals(patientHash, result.verificationHash());
    }

    @Test
    void withoutASigningKeyTheQrIsUnavailableInsteadOfFailing() {
        AttendanceQrService unsigned = new AttendanceQrService(appointments, access, "", 30);
        Appointment appointment = appointment(LocalDate.now().plusDays(1), LocalTime.NOON, LocalTime.of(12, 20));

        var qr = unsigned.patientQr(appointment);

        assertEquals("UNAVAILABLE", qr.state());
        assertNull(qr.payload());
        assertNull(qr.verificationHash());
    }

    private Appointment appointment(LocalDate date, LocalTime start, LocalTime end) {
        return new Appointment(clinic, patient, null, null, "Dr. Lee", date, start, end,
                "ONLINE", "Consultation", 1, null);
    }
}
