package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.AppointmentSlotRequest;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.AppointmentSlotRepository;
import com.careLink.backend.repository.ClinicStaffRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AppointmentSlotServiceTest {
    AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
    ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
    ClinicAccessService access = mock(ClinicAccessService.class);
    ClinicScheduleService schedule = mock(ClinicScheduleService.class);
    AppointmentRepository appointments = mock(AppointmentRepository.class);
    AppointmentSlotService service = new AppointmentSlotService(slots, staff, access, schedule, appointments);
    ClinicPrincipal principal = new ClinicPrincipal("uid", "clinic@example.com");
    AppUser user = new AppUser("uid", "clinic@example.com", "Admin", "+6012");
    Clinic clinic = new Clinic("Clinic", "REG-1", "+6012", "clinic@example.com", "Address", "City", "State", "50000",
            List.of("General Practice"), "Description", "Mon-Fri", "clinics/uid/credentials/doc.pdf");
    AppUser doctorUser = new AppUser("doctor-uid", "doctor@example.com", "Dr. Daniel Lee", "+6013");
    ClinicStaff doctor = new ClinicStaff(doctorUser, clinic, "DOCTOR");

    @BeforeEach
    void verifiedMembership() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        when(access.verifiedAdminClinic(principal)).thenReturn(clinic);
        when(staff.findByIdAndClinicIdAndStaffRole(doctor.getId(), clinic.getId(), "DOCTOR")).thenReturn(Optional.of(doctor));
    }

    @Test
    void rejectsSlotsLongerThanTwentyMinutes() {
        AppointmentSlotRequest request = request("Dr. Aisha Rahman", LocalTime.of(9, 0), LocalTime.of(9, 30));
        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));
        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("20 minutes"));
    }

    @Test
    void rejectsDoctorOutsideClinic() {
        AppointmentSlotRequest request = new AppointmentSlotRequest(futureDate(), LocalTime.of(9, 0),
                LocalTime.of(9, 30), UUID.randomUUID(), "Dr. Unknown", 2, "General consultation", true);
        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));
        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("active doctor"));
    }

    @Test
    void rejectsOverlappingSlotForSameDoctor() {
        when(slots.hasOverlap(any(), any(), eq("Dr. Daniel Lee"), any(), any(), any())).thenReturn(true);
        AppointmentSlotRequest request = request("Dr. Daniel Lee", LocalTime.of(10, 0), LocalTime.of(10, 20));
        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));
        assertEquals(409, error.getStatus().value());
        assertTrue(error.getMessage().contains("10-minute buffer"));
        verify(slots).hasOverlap(clinic.getId(), request.date(), "Dr. Daniel Lee",
                LocalTime.of(9, 50), LocalTime.of(10, 30), new UUID(0L, 0L));
    }

    @Test
    void rejectsCreatingSlotBeforeToday() {
        AppointmentSlotRequest request = new AppointmentSlotRequest(LocalDate.now(ZoneId.of("Asia/Kuala_Lumpur")).minusDays(1),
                LocalTime.of(9, 0), LocalTime.of(9, 30), doctor.getId(), doctor.getUser().getFullName(),
                2, "General consultation", true);

        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));

        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("read-only"));
        verify(slots, never()).save(any());
    }

    @Test
    void rejectsASlotTodayThatHasAlreadyStarted() {
        // Midnight today has always passed, whatever time the test runs.
        AppointmentSlotRequest request = new AppointmentSlotRequest(LocalDate.now(ZoneId.of("Asia/Kuala_Lumpur")),
                LocalTime.MIDNIGHT, LocalTime.of(0, 20), doctor.getId(), doctor.getUser().getFullName(), 1, "General consultation", true);

        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));

        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().startsWith("That time has already passed."));
        verify(slots, never()).save(any());
    }

    @Test
    void aNewSlotKeepsTenMinutesClearOfTheDoctorsWalkIn() {
        ClinicPatient patient = new ClinicPatient(clinic, "PT-1", "Siti", "+60123456789", "900312-14-1002",
                LocalDate.of(1990, 3, 12), "FEMALE", null, null);
        Appointment walkIn = new Appointment(clinic, patient, null, doctor, "Dr. Daniel Lee", futureDate(), LocalTime.of(9, 40),
                LocalTime.of(10, 0), "WALK_IN", "Fever", 1, null);
        when(appointments.findOccupyingBetween(clinic.getId(), futureDate(), futureDate())).thenReturn(List.of(walkIn));
        when(slots.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ApiException error = assertThrows(ApiException.class,
                () -> service.create(principal, request("Dr. Daniel Lee", LocalTime.of(10, 0), LocalTime.of(10, 20))));
        assertEquals(409, error.getStatus().value());
        assertTrue(error.getMessage().contains("walk-in"));

        // 10:00 end + 10-minute buffer, on the half-hour grid: 10:30 is the first slot allowed.
        assertEquals(LocalTime.of(10, 30), service.create(principal, request("Dr. Daniel Lee", LocalTime.of(10, 30),
                LocalTime.of(10, 50))).startTime());
    }

    @Test
    void newSlotsAlwaysAllowOnePatientEvenIfClientSendsAnotherCapacity() {
        when(slots.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var created = service.create(principal, request("Dr. Daniel Lee", LocalTime.of(11, 0), LocalTime.of(11, 20)));

        assertEquals(1, created.capacity());
    }

    private AppointmentSlotRequest request(String doctor, LocalTime start, LocalTime end) {
        return new AppointmentSlotRequest(futureDate(), start, end, this.doctor.getId(), doctor, 2,
                "General consultation", true);
    }

    private LocalDate futureDate() { return LocalDate.now(ZoneId.of("Asia/Kuala_Lumpur")).plusDays(1); }
}
