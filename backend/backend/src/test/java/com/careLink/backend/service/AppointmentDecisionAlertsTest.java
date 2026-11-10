package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.*;
import com.careLink.backend.repository.PatientDeviceRepository;
import com.careLink.backend.service.AppointmentDecisionAlerts.Alert;
import com.careLink.backend.service.AppointmentDecisionAlerts.Decision;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AppointmentDecisionAlertsTest {
    PatientDeviceRepository devices = mock(PatientDeviceRepository.class);
    PushNotificationSender sender = mock(PushNotificationSender.class);
    AppointmentDecisionAlerts alerts = new AppointmentDecisionAlerts(devices, sender);
    PatientRecord record = mock(PatientRecord.class);

    @Test
    void rejectionAlertKeepsTheClinicReasonOffTheLockScreen() {
        Appointment appointment = appointment(record);
        // Only requests made before instant booking can still be rejected.
        org.springframework.test.util.ReflectionTestUtils.setField(appointment, "status", "PENDING_REVIEW");
        appointment.reject(new AppUser("uid", "clinic@example.com", "Admin", "+6012"), "Patient has heart trouble");

        Alert alert = AppointmentDecisionAlerts.alertFor(appointment, Decision.REJECTED).orElseThrow();

        assertEquals("Appointment request rejected", alert.title());
        assertEquals("Heart Clinic could not accept your request for Mon, 9 Nov at 2:30 PM. Tap for details.", alert.body());
        assertFalse(alert.body().contains("heart trouble"));
        assertEquals(appointment.getId().toString(), alert.data().get("appointmentId"));
    }

    @Test
    void patientWithoutAnAppAccountGetsNoAlert() {
        assertTrue(AppointmentDecisionAlerts.alertFor(appointment(null), Decision.CANCELLED).isEmpty());
    }

    @Test
    void alertsEveryPhoneEvenWithRemindersOffAndForgetsDeadPhones() {
        PatientDevice live = device("live-token");
        PatientDevice dead = device("dead-token");
        when(devices.findByPatientId(21L)).thenReturn(List.of(live, dead));
        when(sender.send(eq("live-token"), any(), any(), any())).thenReturn(new PushNotificationSender.Result(true, false, null));
        when(sender.send(eq("dead-token"), any(), any(), any())).thenReturn(new PushNotificationSender.Result(false, true, "UNREGISTERED"));

        alerts.deliver(new Alert(21L, "Title", "Body", Map.of()));

        verify(sender).send("live-token", "Title", "Body", Map.of());
        verify(devices).delete(dead);
        verify(devices, never()).delete(live);
    }

    private PatientDevice device(String token) {
        PatientDevice device = mock(PatientDevice.class);
        when(device.getFcmToken()).thenReturn(token);
        return device;
    }

    private Appointment appointment(PatientRecord patientRecord) {
        Clinic clinic = new Clinic("Heart Clinic", "REG-ALERT", "+6012", "clinic@example.com", "Address", "City", "State",
                "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf");
        ClinicPatient patient = new ClinicPatient(clinic, "PT-1", "Patient One", "+6012", "900101-10-1001",
                LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        patient.linkPatientRecord(patientRecord);
        return new Appointment(clinic, patient, null, null, "Dr. Lim", LocalDate.of(2026, 11, 9), LocalTime.of(14, 30),
                LocalTime.of(15, 0), "ONLINE", "Check-up", 1, null);
    }
}
