package com.careLink.backend.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.careLink.backend.dto.AppointmentResponse;
import com.careLink.backend.dto.PatientBookingResponse;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class AppointmentStatusLifecycleTest {
    @Test
    void onlineAppointmentIsPendingUntilClinicApprovesIt() {
        Appointment appointment = onlineAppointment();

        assertEquals("PENDING_REVIEW", appointment.getStatus());
        assertStatusSynced(appointment);

        appointment.approve(reviewer());

        assertEquals("WAITING", appointment.getStatus());
        assertNotNull(appointment.getAttendanceQrIssuedAt());
        assertStatusSynced(appointment);
    }

    @Test
    void clinicCanRejectAPendingOnlineAppointment() {
        Appointment appointment = onlineAppointment();

        appointment.reject(reviewer(), "Doctor unavailable");

        assertEquals("REJECTED", appointment.getStatus());
        assertEquals("Doctor unavailable", appointment.getReviewReason());
        assertStatusSynced(appointment);
    }

    private Appointment onlineAppointment() {
        Clinic clinic = new Clinic("Clinic", "REG-STATUS", "+6012", "clinic@example.com", "Address", "City",
                "State", "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
        ClinicPatient patient = new ClinicPatient(clinic, "PT-STATUS", "Patient", "+60123456789",
                "900101-14-1001", LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        AppointmentSlot slot = new AppointmentSlot(clinic, LocalDate.of(2026, 11, 2), LocalTime.of(10, 0),
                LocalTime.of(10, 20), "Dr. Lee", 1, "General consultation", true);
        return new Appointment(clinic, patient, slot, "Dr. Lee", slot.getDate(), slot.getStartTime(),
                slot.getEndTime(), "ONLINE", "Check-up", 1, null);
    }

    private AppUser reviewer() {
        return new AppUser("reviewer-uid", "admin@example.com", "Clinic Admin", "+60123456789");
    }

    private void assertStatusSynced(Appointment appointment) {
        String clinicStatus = AppointmentResponse.from(appointment).status();
        String patientStatus = PatientBookingResponse.from(appointment, appointment.getClinic()).status();
        assertEquals(appointment.getStatus(), clinicStatus);
        assertEquals(clinicStatus, patientStatus);
    }
}
