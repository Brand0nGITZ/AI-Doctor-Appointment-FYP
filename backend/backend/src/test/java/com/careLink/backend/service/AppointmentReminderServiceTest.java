package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.*;
import com.careLink.backend.repository.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AppointmentReminderServiceTest {
    // 9:00 AM on 21 Oct 2026 in Kuala Lumpur is 01:00 UTC.
    static final Instant START = Instant.parse("2026-10-21T01:00:00Z");

    AppointmentRepository appointments = mock(AppointmentRepository.class);
    AppointmentReminderRepository reminders = mock(AppointmentReminderRepository.class);
    PatientDeviceRepository devices = mock(PatientDeviceRepository.class);
    PushNotificationSender sender = mock(PushNotificationSender.class);
    AppointmentReminderService service = new AppointmentReminderService(appointments, reminders, devices, sender);

    Appointment appointment = mock(Appointment.class);
    PatientRecord patient = mock(PatientRecord.class);
    PatientDevice phone = mock(PatientDevice.class);
    UUID appointmentId = UUID.randomUUID();

    @BeforeEach
    void upcomingAppointment() {
        Clinic clinic = mock(Clinic.class);
        when(clinic.getName()).thenReturn("KL Family Clinic");
        when(clinic.getAddress()).thenReturn("12 Jalan Ampang");
        when(clinic.getTimezone()).thenReturn("Asia/Kuala_Lumpur");
        ClinicPatient clinicPatient = mock(ClinicPatient.class);
        when(clinicPatient.getPatientRecord()).thenReturn(patient);
        when(appointment.getId()).thenReturn(appointmentId);
        when(appointment.getClinic()).thenReturn(clinic);
        when(appointment.getPatient()).thenReturn(clinicPatient);
        when(appointment.getDoctorName()).thenReturn("Dr. Sarah Tan");
        when(appointment.getDate()).thenReturn(LocalDate.of(2026, 10, 21));
        when(appointment.getStartTime()).thenReturn(LocalTime.of(9, 0));
        when(appointment.getCreatedAt()).thenReturn(START.minus(Duration.ofDays(3)));
        when(appointments.findUpcomingOnlineWithPatientAccount(any(), any())).thenReturn(List.of(appointment));
        when(reminders.findByAppointmentIdIn(any())).thenReturn(List.of());
        when(patient.getId()).thenReturn(7L);
        when(patient.isAppointmentRemindersEnabled()).thenReturn(true);
        when(phone.getFcmToken()).thenReturn("token-1");
        when(devices.findByPatientId(7L)).thenReturn(List.of(phone));
        when(sender.send(any(), any(), any(), any())).thenReturn(new PushNotificationSender.Result(true, false, null));
    }

    @Test
    void dueTypeFollowsTheReminderWindows() {
        assertNull(AppointmentReminderService.dueType(START, START.minus(Duration.ofHours(24)).minusSeconds(1)));
        assertEquals(AppointmentReminder.DAY_BEFORE, AppointmentReminderService.dueType(START, START.minus(Duration.ofHours(24))));
        assertEquals(AppointmentReminder.DAY_BEFORE, AppointmentReminderService.dueType(START, START.minus(Duration.ofMinutes(61))));
        assertEquals(AppointmentReminder.HOUR_BEFORE, AppointmentReminderService.dueType(START, START.minus(Duration.ofHours(1))));
        assertEquals(AppointmentReminder.HOUR_BEFORE, AppointmentReminderService.dueType(START, START.minusSeconds(1)));
        assertNull(AppointmentReminderService.dueType(START, START));
    }

    @Test
    void sendsTheDayBeforeReminderInClinicTimeAndLogsIt() {
        service.sendDueReminders(START.minus(Duration.ofHours(23)));

        ArgumentCaptor<Map<String, String>> data = ArgumentCaptor.captor();
        verify(sender).send(eq("token-1"), eq("Appointment tomorrow"),
                eq("Dr. Sarah Tan at KL Family Clinic, Wed 21 Oct at 9:00 AM."), data.capture());
        assertEquals("DAY_BEFORE", data.getValue().get("reminderType"));
        assertEquals(appointmentId.toString(), data.getValue().get("appointmentId"));
        assertEquals("09:00", data.getValue().get("startTime"));
        AppointmentReminder logged = savedReminder();
        assertEquals("DAY_BEFORE", logged.getReminderType());
        assertEquals("SENT", logged.getStatus());
    }

    @Test
    void sendsTheHourBeforeReminder() {
        service.sendDueReminders(START.minus(Duration.ofMinutes(59)));

        verify(sender).send(eq("token-1"), eq("Your appointment is in 1 hour"),
                eq("Dr. Sarah Tan at KL Family Clinic, 9:00 AM. Please arrive 10 minutes early."), any());
        assertEquals("HOUR_BEFORE", savedReminder().getReminderType());
    }

    @Test
    void neverSendsTheSameReminderTwice() {
        AppointmentReminder alreadySent = mock(AppointmentReminder.class);
        when(alreadySent.getAppointment()).thenReturn(appointment);
        when(alreadySent.getReminderType()).thenReturn(AppointmentReminder.DAY_BEFORE);
        when(reminders.findByAppointmentIdIn(any())).thenReturn(List.of(alreadySent));

        service.sendDueReminders(START.minus(Duration.ofHours(23)));

        verifyNoInteractions(sender);
        verify(reminders, never()).save(any());
    }

    @Test
    void sendsNothingBeforeTheWindowOrAfterTheAppointmentStarts() {
        service.sendDueReminders(START.minus(Duration.ofHours(25)));
        service.sendDueReminders(START.plusSeconds(1));

        verifyNoInteractions(sender);
        verify(reminders, never()).save(any());
    }

    @Test
    void skipsAReminderWhoseTimeHadPassedWhenTheAppointmentWasBooked() {
        when(appointment.getCreatedAt()).thenReturn(START.minus(Duration.ofHours(5)));

        service.sendDueReminders(START.minus(Duration.ofHours(4)));

        verifyNoInteractions(sender);
        assertEquals("SKIPPED", savedReminder().getStatus());
        assertEquals("DAY_BEFORE", savedReminder().getReminderType());
    }

    @Test
    void countsFromTheClinicApprovalWhenTheBookingWasApprovedLate() {
        when(appointment.getReviewedAt()).thenReturn(START.minus(Duration.ofHours(5)));

        service.sendDueReminders(START.minus(Duration.ofHours(4)));
        verifyNoInteractions(sender);
        assertEquals("SKIPPED", savedReminder().getStatus());

        service.sendDueReminders(START.minus(Duration.ofMinutes(30)));
        verify(sender).send(any(), eq("Your appointment is in 1 hour"), any(), any());
    }

    @Test
    void skipsAPatientWhoHasAlreadyCheckedIn() {
        when(appointment.getAttendanceCheckedInAt()).thenReturn(START.minus(Duration.ofMinutes(40)));

        service.sendDueReminders(START.minus(Duration.ofMinutes(30)));

        verifyNoInteractions(sender);
        assertEquals("The patient has already checked in.", savedReminder().getDetail());
    }

    @Test
    void saysTodayWhenTheDayBeforeReminderGoesOutOnTheVisitDay() {
        // 7:00 AM in Kuala Lumpur on the appointment day, e.g. after the server was down overnight.
        service.sendDueReminders(START.minus(Duration.ofHours(2)));

        verify(sender).send(any(), eq("Appointment today"), any(), any());
    }

    @Test
    void skipsWhenThePatientTurnedRemindersOff() {
        when(patient.isAppointmentRemindersEnabled()).thenReturn(false);

        service.sendDueReminders(START.minus(Duration.ofMinutes(30)));

        verifyNoInteractions(sender);
        assertEquals("SKIPPED", savedReminder().getStatus());
    }

    @Test
    void logsAFailureWhenNoDeviceIsRegistered() {
        when(devices.findByPatientId(7L)).thenReturn(List.of());

        service.sendDueReminders(START.minus(Duration.ofMinutes(30)));

        verifyNoInteractions(sender);
        assertEquals("FAILED", savedReminder().getStatus());
    }

    @Test
    void removesATokenFirebaseNoLongerRecognisesAndLogsTheFailure() {
        when(sender.send(any(), any(), any(), any()))
                .thenReturn(new PushNotificationSender.Result(false, true, "UNREGISTERED: gone"));

        service.sendDueReminders(START.minus(Duration.ofMinutes(30)));

        verify(devices).delete(phone);
        AppointmentReminder logged = savedReminder();
        assertEquals("FAILED", logged.getStatus());
        assertTrue(logged.getDetail().contains("UNREGISTERED"));
    }

    @Test
    void countsTheReminderAsSentWhenAnyDeviceReceivesIt() {
        PatientDevice tablet = mock(PatientDevice.class);
        when(tablet.getFcmToken()).thenReturn("token-2");
        when(devices.findByPatientId(7L)).thenReturn(List.of(phone, tablet));
        when(sender.send(eq("token-2"), any(), any(), any()))
                .thenReturn(new PushNotificationSender.Result(false, false, "UNAVAILABLE: try later"));

        service.sendDueReminders(START.minus(Duration.ofMinutes(30)));

        verify(devices, never()).delete(any());
        AppointmentReminder logged = savedReminder();
        assertEquals("SENT", logged.getStatus());
        assertEquals("Delivered to 1 of 2 device(s).", logged.getDetail());
    }

    private AppointmentReminder savedReminder() {
        ArgumentCaptor<AppointmentReminder> saved = ArgumentCaptor.forClass(AppointmentReminder.class);
        verify(reminders, atLeastOnce()).save(saved.capture());
        return saved.getValue();
    }
}
