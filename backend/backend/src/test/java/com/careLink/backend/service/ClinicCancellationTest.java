package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class ClinicCancellationTest {
    static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    AppointmentRepository appointments = mock(AppointmentRepository.class);
    ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
    AppointmentService service = new AppointmentService(appointments, mock(AppointmentSlotRepository.class),
            mock(ClinicPatientRepository.class), mock(PatientRecordRepository.class), staff, mock(ApplicationEventPublisher.class),
            mock(ClinicScheduleExceptionRepository.class));
    ClinicPrincipal principal = new ClinicPrincipal("uid", "clinic@example.com");
    Clinic clinic = new Clinic("Clinic", "REG-CANCEL", "+6012", "clinic@example.com", "Address", "City", "State",
            "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");

    ClinicCancellationTest() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        when(staff.findByUserFirebaseUid("uid")).thenReturn(Optional.of(
                new ClinicStaff(new AppUser("uid", "clinic@example.com", "Admin", "+6012"), clinic)));
    }

    Appointment bookingStartingIn(Duration fromNow, String source) {
        LocalDateTime start = LocalDateTime.now(CLINIC_ZONE).plus(fromNow).withSecond(0).withNano(0);
        Appointment appointment = new Appointment(clinic, mock(ClinicPatient.class), null, "Dr. Tan", start.toLocalDate(),
                start.toLocalTime(), start.toLocalTime().plusMinutes(20), source, "Fever", 1, null);
        when(appointments.findByIdAndClinicId(appointment.getId(), clinic.getId())).thenReturn(Optional.of(appointment));
        return appointment;
    }

    @Test
    void cancelsWithTheChosenReasonWhenMoreThanAnHourAhead() {
        Appointment appointment = bookingStartingIn(Duration.ofHours(3), "ONLINE");

        var result = service.cancelByClinic(principal, appointment.getId(), "Doctor unavailable", "Dr. Tan is on emergency leave.");

        assertEquals("CANCELLED", result.status());
        assertEquals("Doctor unavailable: Dr. Tan is on emergency leave.", result.reviewReason());
    }

    @Test
    void refusesWithinTheLastHour() {
        Appointment appointment = bookingStartingIn(Duration.ofMinutes(50), "ONLINE");

        var error = assertThrows(ApiException.class,
                () -> service.cancelByClinic(principal, appointment.getId(), "Doctor unavailable", "Sorry."));

        assertTrue(error.getMessage().startsWith("Clinics can only cancel a booking at least 1 hour before it starts."));
        assertEquals("WAITING", appointment.getStatus());
    }

    @Test
    void requiresOneOfTheListedReasons() {
        Appointment appointment = bookingStartingIn(Duration.ofHours(3), "ONLINE");

        var error = assertThrows(ApiException.class,
                () -> service.cancelByClinic(principal, appointment.getId(), "Felt like it", "Sorry."));

        assertEquals("Choose one of the listed cancellation reasons.", error.getMessage());
    }
}
