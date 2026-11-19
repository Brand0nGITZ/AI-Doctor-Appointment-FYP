package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.MedicationScheduleResponse;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

class MedicationReminderServiceTest {
    static final ZoneId KL = ZoneId.of("Asia/Kuala_Lumpur");
    // 9 Nov 2026, 8:00 AM in Kuala Lumpur.
    static final Instant EIGHT_AM = Instant.parse("2026-11-09T00:00:00Z");

    MedicationDoseRepository doses = mock(MedicationDoseRepository.class);
    PatientDeviceRepository devices = mock(PatientDeviceRepository.class);
    PushNotificationSender sender = mock(PushNotificationSender.class);
    PatientNotificationService patients = mock(PatientNotificationService.class);
    MedicationReminderService service = new MedicationReminderService(doses, devices, sender, patients);

    ClinicPrincipal principal = new ClinicPrincipal("patient-uid", "patient@example.com");
    PatientRecord patient = mock(PatientRecord.class);
    PatientDevice phone = mock(PatientDevice.class);

    @BeforeEach
    void setup() {
        when(patient.getId()).thenReturn(7L);
        when(patient.isMedicationRemindersEnabled()).thenReturn(true);
        when(patients.requirePatient(principal)).thenReturn(patient);
        when(phone.getFcmToken()).thenReturn("token-1");
        when(devices.findByPatientId(7L)).thenReturn(List.of(phone));
        when(sender.send(any(), any(), any(), any())).thenReturn(new PushNotificationSender.Result(true, false, null));
        when(doses.findPaidPrescriptionsSince(any(), any())).thenReturn(List.of());
        when(doses.findFirstByPatientIdAndTakenAtIsNullAndDueAtAfterOrderByDueAtAsc(any(), any())).thenReturn(Optional.empty());
    }

    TreatmentPrescription prescription(String name, String dosage, int quantity) {
        return new TreatmentPrescription("CODE", name, dosage, quantity, new BigDecimal("1.00"));
    }

    MedicationDose dose(TreatmentPrescription prescription, Instant dueAt) {
        return new MedicationDose(prescription, patient, 1, dueAt);
    }

    @Test
    void everyCatalogueDosageGetsTheAgreedTimesAndUnits() {
        record Case(String dosage, int timesPerDay, int units) {}
        for (Case c : List.of(
                new Case("1 tablet once daily", 1, 1),
                new Case("1 capsule once daily before food", 1, 1),
                new Case("2 tablets once daily", 1, 2),
                new Case("1 tablet twice daily after food", 2, 1),
                new Case("1 tablet three times daily with food", 3, 1),
                new Case("2 tablets three times daily", 3, 2),
                new Case("5 mL three times daily", 3, 1),
                new Case("10 mL three times daily", 3, 2),
                new Case("10 mL at night", 1, 2),
                new Case("1 tablet at night", 1, 1),
                new Case("1 sachet twice daily", 2, 1),
                new Case("1 tablet when required", 0, 1),
                new Case("1 tablet when required after food", 0, 1),
                new Case("1 sachet after each loose stool", 0, 1))) {
            assertEquals(c.timesPerDay(), MedicationSchedule.timesFor(c.dosage()).size(), c.dosage());
            assertEquals(c.units(), MedicationSchedule.unitsPerDose(c.dosage()), c.dosage());
        }
    }

    @Test
    void instructionKeepsTheFoodWordingAndDropsTheTiming() {
        assertEquals("1 capsule before food", MedicationSchedule.instruction("1 capsule twice daily before food"));
        assertEquals("1 tablet with food", MedicationSchedule.instruction("1 tablet three times daily with food"));
        assertEquals("10 mL", MedicationSchedule.instruction("10 mL at night"));
    }

    @Test
    void courseStartsAtTheNextDoseAfterPaymentAndStopsWhenTheMedicineRunsOut() {
        // Paid at 3:00 PM: 2 PM has passed, so the first dose is 8 PM.
        Instant paid = EIGHT_AM.plus(Duration.ofHours(7));
        List<Instant> due = MedicationSchedule.dueTimes(MedicationSchedule.timesFor("2 tablets three times daily"), "2 tablets three times daily", 9, paid, KL);

        assertEquals(4, due.size(), "9 tablets at 2 per dose is 4 full doses");
        assertEquals(LocalDateTime.of(2026, 11, 9, 20, 0), LocalDateTime.ofInstant(due.get(0), KL));
        assertEquals(LocalDateTime.of(2026, 11, 10, 8, 0), LocalDateTime.ofInstant(due.get(1), KL));
        assertEquals(LocalDateTime.of(2026, 11, 10, 20, 0), LocalDateTime.ofInstant(due.get(3), KL));
    }

    @Test
    void theDoctorsOwnTimesReplaceTheUsualOnes() {
        TreatmentPrescription prescription = new TreatmentPrescription("PCM500", "Paracetamol 500 mg",
                "1 tablet twice daily", 4, new BigDecimal("0.50"));
        assertEquals(List.of(LocalTime.of(8, 0), LocalTime.of(20, 0)), MedicationSchedule.timesFor(prescription));

        prescription.setReminderTimes(List.of(LocalTime.of(9, 30), LocalTime.of(21, 30)));
        // Paid at 9:15 AM: the first reminder is 9:30 AM the same morning, not 8 PM.
        List<Instant> due = MedicationSchedule.dueTimes(MedicationSchedule.timesFor(prescription),
                prescription.getDosage(), prescription.getQuantity(), EIGHT_AM.plus(Duration.ofMinutes(75)), KL);

        assertEquals(LocalDateTime.of(2026, 11, 9, 9, 30), LocalDateTime.ofInstant(due.get(0), KL));
        assertEquals(LocalDateTime.of(2026, 11, 9, 21, 30), LocalDateTime.ofInstant(due.get(1), KL));
        assertEquals(4, due.size());
    }

    @Test
    void whenRequiredMedicineGetsNoDoses() {
        assertTrue(MedicationSchedule.dueTimes(MedicationSchedule.timesFor("1 tablet when required"), "1 tablet when required", 10, EIGHT_AM, KL).isEmpty());
    }

    @Test
    void paymentCreatesOneDoseRowPerDose() {
        Clinic clinic = mock(Clinic.class);
        when(clinic.getTimezone()).thenReturn("Asia/Kuala_Lumpur");
        ClinicPatient clinicPatient = mock(ClinicPatient.class);
        when(clinicPatient.getPatientRecord()).thenReturn(patient);
        Appointment appointment = mock(Appointment.class);
        when(appointment.getPatient()).thenReturn(clinicPatient);
        Treatment treatment = mock(Treatment.class);
        when(treatment.getClinic()).thenReturn(clinic);
        when(treatment.getAppointment()).thenReturn(appointment);
        when(treatment.getPrescriptions()).thenReturn(List.of(
                prescription("Amoxicillin 500 mg", "1 capsule twice daily", 4),
                prescription("Paracetamol 500 mg", "1 tablet when required", 10)));
        Invoice invoice = mock(Invoice.class);
        when(invoice.getTreatment()).thenReturn(treatment);
        when(invoice.getPaidAt()).thenReturn(EIGHT_AM);

        service.scheduleFor(invoice);

        verify(doses, times(4)).save(any(MedicationDose.class));
    }

    @Test
    void walkInWithoutAnAppAccountGetsNoDoses() {
        ClinicPatient clinicPatient = mock(ClinicPatient.class);
        Appointment appointment = mock(Appointment.class);
        when(appointment.getPatient()).thenReturn(clinicPatient);
        Treatment treatment = mock(Treatment.class);
        when(treatment.getAppointment()).thenReturn(appointment);
        Invoice invoice = mock(Invoice.class);
        when(invoice.getTreatment()).thenReturn(treatment);

        service.scheduleFor(invoice);

        verify(doses, never()).save(any());
    }

    @Test
    void medicinesDueTogetherGoOutAsOneNotification() {
        MedicationDose amox = dose(prescription("Amoxicillin 500 mg", "1 capsule three times daily", 15), EIGHT_AM);
        MedicationDose omep = dose(prescription("Omeprazole 20 mg", "1 capsule once daily before food", 5), EIGHT_AM);
        when(doses.findRemindersDue(EIGHT_AM)).thenReturn(List.of(amox, omep));

        service.sendDueReminders(EIGHT_AM);

        ArgumentCaptor<String> title = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(sender, times(1)).send(eq("token-1"), title.capture(), body.capture(), eq(Map.of("type", "MEDICATION_REMINDER")));
        assertEquals("Time to take 2 medicines", title.getValue());
        assertEquals("Amoxicillin 500 mg: 1 capsule, Omeprazole 20 mg: 1 capsule before food", body.getValue());
        assertEquals("SENT", amox.getDeliveryStatus());
        assertNull(amox.getRemindAt(), "a sent reminder must not be sent again");
    }

    @Test
    void switchedOffRemindersAreSkippedAndLogged() {
        when(patient.isMedicationRemindersEnabled()).thenReturn(false);
        MedicationDose dose = dose(prescription("Amoxicillin 500 mg", "1 capsule twice daily", 4), EIGHT_AM);
        when(doses.findRemindersDue(EIGHT_AM)).thenReturn(List.of(dose));

        service.sendDueReminders(EIGHT_AM);

        verifyNoInteractions(sender);
        assertEquals("SKIPPED", dose.getDeliveryStatus());
    }

    @Test
    void reminderForAnAlreadyMissedDoseIsNotSent() {
        MedicationDose dose = dose(prescription("Amoxicillin 500 mg", "1 capsule twice daily", 4), EIGHT_AM);
        Instant later = EIGHT_AM.plus(MedicationDose.MISSED_AFTER);
        when(doses.findRemindersDue(later)).thenReturn(List.of(dose));

        service.sendDueReminders(later);

        verifyNoInteractions(sender);
        assertEquals("SKIPPED", dose.getDeliveryStatus());
    }

    @Test
    void phoneWithNoDeviceIsLoggedAsFailed() {
        when(devices.findByPatientId(7L)).thenReturn(List.of());
        MedicationDose dose = dose(prescription("Amoxicillin 500 mg", "1 capsule twice daily", 4), EIGHT_AM);
        when(doses.findRemindersDue(EIGHT_AM)).thenReturn(List.of(dose));

        service.sendDueReminders(EIGHT_AM);

        assertEquals("FAILED", dose.getDeliveryStatus());
    }

    @Test
    void doseMovesFromUpcomingToDueToMissed() {
        MedicationDose dose = dose(prescription("Amoxicillin 500 mg", "1 capsule twice daily", 4), EIGHT_AM);

        assertEquals("UPCOMING", dose.statusAt(EIGHT_AM.minusSeconds(1)));
        assertEquals("DUE", dose.statusAt(EIGHT_AM));
        assertEquals("DUE", dose.statusAt(EIGHT_AM.plus(Duration.ofHours(4)).minusSeconds(1)));
        assertEquals("MISSED", dose.statusAt(EIGHT_AM.plus(Duration.ofHours(4))));
    }

    @Test
    void nextDoseIsWordedInMalaysianTime() {
        MedicationDose dose = dose(prescription("Amoxicillin 500 mg", "1 capsule twice daily", 4), EIGHT_AM.plus(Duration.ofHours(12)));
        when(doses.findForPatientBetween(any(), any(), any())).thenReturn(List.of());
        when(doses.findFirstByPatientIdAndTakenAtIsNullAndDueAtAfterOrderByDueAtAsc(any(), any())).thenReturn(Optional.of(dose));

        assertEquals("Today at 8:00 PM", service.schedule(principal, EIGHT_AM).nextDoseLabel());
        assertEquals("Tomorrow at 8:00 PM", service.schedule(principal, EIGHT_AM.minus(Duration.ofDays(1))).nextDoseLabel());
        assertEquals("Mon 9 Nov at 8:00 PM", service.schedule(principal, EIGHT_AM.minus(Duration.ofDays(3))).nextDoseLabel());
    }

    @Test
    void nextDoseNamesOnlyTheMedicinesDueThenEvenWhenThatIsTomorrow() {
        Instant tomorrow = EIGHT_AM.plus(Duration.ofDays(1));
        MedicationDose amox = dose(treated(prescription("Amoxicillin 500 mg", "1 capsule twice daily", 4)), tomorrow);
        MedicationDose omep = dose(treated(prescription("Omeprazole 20 mg", "1 capsule once daily before food", 5)), tomorrow);
        MedicationDose alreadyTaken = dose(treated(prescription("Vitamin C", "1 tablet once daily", 5)), tomorrow);
        alreadyTaken.markTaken(EIGHT_AM);
        when(doses.findForPatientBetween(any(), any(), any())).thenReturn(List.of());
        when(doses.findForPatientBetween(any(), eq(tomorrow), any())).thenReturn(List.of(amox, omep, alreadyTaken));
        when(doses.findFirstByPatientIdAndTakenAtIsNullAndDueAtAfterOrderByDueAtAsc(any(), any())).thenReturn(Optional.of(amox));

        assertEquals(List.of("Amoxicillin 500 mg", "Omeprazole 20 mg"), service.schedule(principal, EIGHT_AM).nextDoseMedicines());
    }

    @Test
    void takenDoseIsSavedAndStopsItsReminder() {
        TreatmentPrescription prescription = treated(prescription("Amoxicillin 500 mg", "1 capsule twice daily", 4));
        MedicationDose dose = dose(prescription, EIGHT_AM);
        when(doses.findByIdAndPatientId(dose.getId(), 7L)).thenReturn(Optional.of(dose));
        when(doses.findForPatientBetween(any(), any(), any())).thenReturn(List.of(dose));

        MedicationScheduleResponse result = service.markTaken(principal, dose.getId(), EIGHT_AM.plusSeconds(60));

        assertEquals("TAKEN", result.doses().get(0).status());
        assertEquals("8:00 AM", result.doses().get(0).timeLabel());
        assertEquals(1, result.doses().get(0).doseNumber());
        assertEquals(4, result.doses().get(0).totalDoses());
        assertNull(dose.getRemindAt());
    }

    @Test
    void doseCannotBeMarkedBeforeItIsDueOrAfterItIsMissed() {
        MedicationDose dose = dose(prescription("Amoxicillin 500 mg", "1 capsule twice daily", 4), EIGHT_AM);
        when(doses.findByIdAndPatientId(dose.getId(), 7L)).thenReturn(Optional.of(dose));

        ApiException early = assertThrows(ApiException.class,
                () -> service.markTaken(principal, dose.getId(), EIGHT_AM.minusSeconds(60)));
        ApiException late = assertThrows(ApiException.class,
                () -> service.markTaken(principal, dose.getId(), EIGHT_AM.plus(Duration.ofHours(5))));

        assertEquals(HttpStatus.CONFLICT, early.getStatus());
        assertEquals(HttpStatus.CONFLICT, late.getStatus());
        assertNull(dose.getTakenAt());
    }

    @Test
    void anotherPatientsDoseIsNotFound() {
        UUID someoneElses = UUID.randomUUID();
        when(doses.findByIdAndPatientId(someoneElses, 7L)).thenReturn(Optional.empty());

        ApiException refused = assertThrows(ApiException.class, () -> service.markTaken(principal, someoneElses, EIGHT_AM));

        assertEquals(HttpStatus.NOT_FOUND, refused.getStatus());
    }

    @Test
    void snoozeResendsTenMinutesLater() {
        MedicationDose dose = dose(treated(prescription("Amoxicillin 500 mg", "1 capsule twice daily", 4)), EIGHT_AM);
        dose.recordDelivery("SENT", "Delivered.");
        when(doses.findForPatientBetween(any(), any(), any())).thenReturn(List.of(dose));
        Instant now = EIGHT_AM.plusSeconds(120);

        service.snooze(principal, now);

        assertEquals(now.plus(Duration.ofMinutes(10)), dose.getRemindAt());
    }

    @Test
    void snoozeIsRefusedWhenNothingIsDue() {
        when(doses.findForPatientBetween(any(), any(), any())).thenReturn(List.of());

        ApiException refused = assertThrows(ApiException.class, () -> service.snooze(principal, EIGHT_AM));

        assertEquals(HttpStatus.CONFLICT, refused.getStatus());
    }

    @Test
    void whenRequiredMedicineIsListedWithoutAReminder() {
        when(doses.findForPatientBetween(any(), any(), any())).thenReturn(List.of());
        List<TreatmentPrescription> paid = List.of(
                treated(prescription("Paracetamol 500 mg", "1 tablet when required", 10)),
                treated(prescription("Amoxicillin 500 mg", "1 capsule twice daily", 4)));
        when(doses.findPaidPrescriptionsSince(any(), any())).thenReturn(paid);

        MedicationScheduleResponse result = service.schedule(principal, EIGHT_AM);

        assertEquals(1, result.asNeeded().size());
        assertEquals("Paracetamol 500 mg", result.asNeeded().get(0).medicationName());
    }

    private TreatmentPrescription treated(TreatmentPrescription prescription) {
        Treatment treatment = mock(Treatment.class);
        when(treatment.getDoctorName()).thenReturn("Dr. Lee");
        prescription.attachTo(treatment);
        return prescription;
    }
}
