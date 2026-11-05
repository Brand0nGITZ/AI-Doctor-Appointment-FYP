package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DoctorDashboardServiceTest {
    private final ClinicAccessService access = mock(ClinicAccessService.class);
    private final AppointmentRepository appointments = mock(AppointmentRepository.class);
    private final DoctorDashboardService service = new DoctorDashboardService(access, appointments);
    private final ClinicPrincipal principal = new ClinicPrincipal("doctor-uid", "doctor@example.com");
    private final ClinicStaff member = mock(ClinicStaff.class);
    private final Clinic clinic = mock(Clinic.class);
    private final AppUser user = mock(AppUser.class);
    private final UUID clinicId = UUID.randomUUID();
    private final UUID staffId = UUID.randomUUID();

    @BeforeEach
    void doctor() {
        when(access.verifiedDoctorMembership(principal, true)).thenReturn(member);
        when(member.getClinic()).thenReturn(clinic);
        when(member.getUser()).thenReturn(user);
        when(member.getId()).thenReturn(staffId);
        when(clinic.getId()).thenReturn(clinicId);
        when(clinic.getName()).thenReturn("CareLink Clinic");
        when(user.getFullName()).thenReturn("Dr Lee");
        when(user.isMustChangePassword()).thenReturn(false);
    }

    @Test
    void approvedOnlinePatientIsHiddenUntilAttendanceCheckIn() {
        LocalDate date = LocalDate.of(2026, 11, 5);
        Appointment appointment = mock(Appointment.class);
        when(appointment.getStatus()).thenReturn("WAITING");
        when(appointment.getBookingSource()).thenReturn("ONLINE");
        when(appointment.getAttendanceCheckedInAt()).thenReturn(null);
        when(appointments.findByClinicIdAndDoctorStaffIdAndDateAndStatusInOrderByStartTimeAsc(
                clinicId, staffId, date, List.of("WAITING", "IN_CONSULTATION", "COMPLETED")))
                .thenReturn(List.of(appointment));

        var dashboard = service.dashboard(principal, date);

        assertEquals(0, dashboard.total());
        assertTrue(dashboard.appointments().isEmpty());
    }

    @Test
    void consultationCannotStartBeforeOnlineAttendanceCheckIn() {
        UUID appointmentId = UUID.randomUUID();
        Appointment appointment = mock(Appointment.class);
        when(appointment.getBookingSource()).thenReturn("ONLINE");
        when(appointment.getAttendanceCheckedInAt()).thenReturn(null);
        when(appointments.findByIdAndClinicIdAndDoctorStaffId(appointmentId, clinicId, staffId))
                .thenReturn(Optional.of(appointment));

        ApiException exception = assertThrows(ApiException.class,
                () -> service.start(principal, appointmentId));

        assertEquals(409, exception.getStatus().value());
        assertTrue(exception.getMessage().contains("attendance check-in"));
        verify(appointment, never()).startConsultation();
    }
}
