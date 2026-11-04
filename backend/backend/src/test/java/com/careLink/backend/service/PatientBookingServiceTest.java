package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.AttendanceQrResponse;
import com.careLink.backend.dto.PatientBookingRequest;
import com.careLink.backend.dto.PatientBookingResponse;
import com.careLink.backend.entity.*;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PatientBookingServiceTest {
    AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
    AppointmentRepository appointments = mock(AppointmentRepository.class);
    PatientRecordRepository patientRecords = mock(PatientRecordRepository.class);
    ClinicPatientRepository clinicPatients = mock(ClinicPatientRepository.class);
    AiConsultationRepository consultations = mock(AiConsultationRepository.class);
    AttendanceQrService attendanceQr = mock(AttendanceQrService.class);
    ClinicScheduleService schedule = mock(ClinicScheduleService.class);
    PatientBookingService service = new PatientBookingService(slots, appointments, patientRecords, clinicPatients,
            consultations, attendanceQr, schedule);
    ClinicPrincipal principal = new ClinicPrincipal("patient-uid", "patient@example.com");
    PatientRecord patientRecord = mock(PatientRecord.class);
    AppUser appUser = mock(AppUser.class);

    @BeforeEach
    void activePatient() {
        when(schedule.allows(any(AppointmentSlot.class))).thenReturn(true);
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

        var result = service.clinics(principal, date, date.plusDays(7), null);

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

        var result = service.book(principal, new PatientBookingRequest(slot.getId(), "Persistent cough", null));

        assertEquals(clinic.getId(), result.clinicId());
        assertEquals(slot.getId(), result.slotId());
        assertEquals("PENDING_REVIEW", result.status());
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

    @Test
    void listsTheNextVisitFirstAndMovesFinishedOrMissedVisitsToThePast() {
        Clinic clinic = verifiedClinic();
        ClinicPatient clinicPatient = mock(ClinicPatient.class);
        Instant future = Instant.now().plusSeconds(3600);
        Instant over = Instant.now().minusSeconds(3600);
        Appointment later = online(clinic, clinicPatient, LocalDate.now().plusDays(5));
        Appointment next = online(clinic, clinicPatient, LocalDate.now().plusDays(1));
        Appointment missed = online(clinic, clinicPatient, LocalDate.now().minusDays(7));
        Appointment cancelled = online(clinic, clinicPatient, LocalDate.now().plusDays(2));
        cancelled.cancel();
        // The repository returns newest booked first, so the soonest visit is not first here.
        when(appointments.findByPatientPatientRecordAppUserFirebaseUidOrderByCreatedAtDesc("patient-uid"))
                .thenReturn(List.of(cancelled, missed, later, next));
        when(attendanceQr.patientQr(any())).thenReturn(qrUntil(future));
        when(attendanceQr.patientQr(missed)).thenReturn(qrUntil(over));

        var result = service.appointments(principal);

        assertEquals(List.of(next.getId(), later.getId(), cancelled.getId(), missed.getId()),
                result.stream().map(PatientBookingResponse::appointmentId).toList());
        assertEquals(List.of(true, true, false, false), result.stream().map(PatientBookingResponse::upcoming).toList());
    }

    @Test
    void checkedInPatientStaysUpcomingAfterCheckInCloses() {
        Clinic clinic = verifiedClinic();
        Appointment appointment = online(clinic, mock(ClinicPatient.class), LocalDate.now().minusDays(1));
        appointment.approve(new AppUser("admin", "clinic@example.com", "Admin", "+6012"));
        appointment.checkIn(new AppUser("admin", "clinic@example.com", "Admin", "+6012"), Instant.now());
        when(appointments.findPatientAppointment(appointment.getId(), "patient-uid")).thenReturn(Optional.of(appointment));
        when(attendanceQr.patientQr(appointment)).thenReturn(qrUntil(Instant.now().minusSeconds(3600)));

        assertTrue(service.appointment(principal, appointment.getId()).upcoming());
    }

    private static Appointment online(Clinic clinic, ClinicPatient patient, LocalDate date) {
        return new Appointment(clinic, patient, null, "Dr. Clinic", date, LocalTime.of(9, 0), LocalTime.of(9, 30),
                "ONLINE", "Persistent cough", 1, null);
    }

    private static AttendanceQrResponse qrUntil(Instant validUntil) {
        return new AttendanceQrResponse("UNAVAILABLE", null, validUntil, validUntil, null, "");
    }

    @Test
    void checkedInAppointmentCannotBeCancelledByThePatient() {
        Clinic clinic = verifiedClinic();
        AppointmentSlot slot = new AppointmentSlot(clinic, LocalDate.now(), LocalTime.of(9, 0),
                LocalTime.of(9, 30), "Dr. Clinic", 1, "General consultation", true);
        slot.book();
        Appointment appointment = new Appointment(clinic, mock(ClinicPatient.class), slot, "Dr. Clinic", slot.getDate(),
                slot.getStartTime(), slot.getEndTime(), "ONLINE", "Persistent cough", 1, null);
        appointment.approve(mock(AppUser.class));
        appointment.checkIn(mock(AppUser.class), java.time.Instant.now());
        when(appointments.findPatientAppointmentForUpdate(appointment.getId(), "patient-uid"))
                .thenReturn(Optional.of(appointment));

        var error = assertThrows(com.careLink.backend.exception.ApiException.class,
                () -> service.cancel(principal, appointment.getId()));

        assertEquals(409, error.getStatus().value());
        assertEquals("WAITING", appointment.getStatus());
        assertEquals(1, slot.getBookedCount());
    }

    @Test
    void triageSpecialtyClinicsAreRecommendedBeforeEarlierGeneralClinics() {
        LocalDate date = LocalDate.now().plusDays(2);
        Clinic general = verifiedClinic("General Practice");
        Clinic skin = verifiedClinic("General Practice", "Dermatology");
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(List.of(
                slot(general, date, 9), slot(skin, date, 15)));
        completedTriage(7L, "ROUTINE", "Dermatology");

        var result = service.clinics(principal, date, date.plusDays(7), 7L);

        assertEquals(skin.getId(), result.getFirst().id());
        assertEquals("Dermatology", result.getFirst().recommendedFor());
        assertNull(result.getLast().recommendedFor());
    }

    @Test
    void generalPracticeIsRecommendedWhenNoClinicOffersTheTriageSpecialty() {
        LocalDate date = LocalDate.now().plusDays(2);
        Clinic general = verifiedClinic("General Practice");
        Clinic vaccines = verifiedClinic("Vaccination");
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(List.of(
                slot(vaccines, date, 9), slot(general, date, 10)));
        completedTriage(7L, "ROUTINE", "Cardiology");

        var result = service.clinics(principal, date, date.plusDays(7), 7L);

        assertEquals(general.getId(), result.getFirst().id());
        assertEquals("General Practice", result.getFirst().recommendedFor());
        assertNull(result.getLast().recommendedFor());
    }

    @Test
    void atMostFiveClinicsAreRecommended() {
        LocalDate date = LocalDate.now().plusDays(2);
        List<AppointmentSlot> available = new java.util.ArrayList<>();
        for (int hour = 8; hour < 15; hour++) available.add(slot(verifiedClinic("ENT"), date, hour));
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(available);
        completedTriage(7L, "URGENT", "ENT");

        var result = service.clinics(principal, date, date.plusDays(7), 7L);

        assertEquals(7, result.size());
        assertEquals(5, result.stream().filter(clinic -> clinic.recommendedFor() != null).count());
    }

    @Test
    void bookingFromTriageUsesTheStoredResultAsVisitReasonAndLinksTheSession() {
        Clinic clinic = verifiedClinic("Dermatology");
        LocalDate date = LocalDate.now().plusDays(2);
        AppointmentSlot slot = slot(clinic, date, 9);
        AiConsultation triage = completedTriage(7L, "ROUTINE", "Dermatology");
        when(consultations.findOwnedForUpdate(7L, "patient-uid")).thenReturn(Optional.of(triage));
        when(appointments.findFirstByTriageConsultationIdAndStatusNotIn(7L, List.of("CANCELLED", "REJECTED"))).thenReturn(Optional.empty());
        bookableSlot(clinic, slot);

        var result = service.book(principal, new PatientBookingRequest(slot.getId(), "typed by patient", 7L));

        Appointment saved = captureAppointment();
        assertEquals("AI symptom assessment (ROUTINE, Dermatology): Itchy rash for two weeks.", saved.getVisitReason());
        assertSame(triage, saved.getTriageConsultation());
        assertEquals(7L, result.triageSessionId());
    }

    @Test
    void repeatingTheSameTriageBookingReturnsTheOriginalAppointment() {
        Clinic clinic = verifiedClinic("Dermatology");
        AppointmentSlot slot = slot(clinic, LocalDate.now().plusDays(2), 9);
        AiConsultation triage = completedTriage(7L, "ROUTINE", "Dermatology");
        Appointment original = new Appointment(clinic, mock(ClinicPatient.class), slot, "Dr. Clinic", slot.getDate(),
                slot.getStartTime(), slot.getEndTime(), "ONLINE", "reason", 1, null);
        original.linkTriage(triage);
        when(consultations.findOwnedForUpdate(7L, "patient-uid")).thenReturn(Optional.of(triage));
        when(appointments.findFirstByTriageConsultationIdAndStatusNotIn(7L, List.of("CANCELLED", "REJECTED"))).thenReturn(Optional.of(original));

        var result = service.book(principal, new PatientBookingRequest(slot.getId(), null, 7L));

        assertEquals(original.getId(), result.appointmentId());
        verify(appointments, never()).save(any());
        assertEquals(0, slot.getBookedCount());
    }

    @Test
    void triageAlreadyLinkedToAnotherSlotIsRejected() {
        Clinic clinic = verifiedClinic("Dermatology");
        AppointmentSlot booked = slot(clinic, LocalDate.now().plusDays(2), 9);
        AiConsultation triage = completedTriage(7L, "ROUTINE", "Dermatology");
        Appointment original = new Appointment(clinic, mock(ClinicPatient.class), booked, "Dr. Clinic",
                booked.getDate(), booked.getStartTime(), booked.getEndTime(), "ONLINE", "reason", 1, null);
        when(consultations.findOwnedForUpdate(7L, "patient-uid")).thenReturn(Optional.of(triage));
        when(appointments.findFirstByTriageConsultationIdAndStatusNotIn(7L, List.of("CANCELLED", "REJECTED"))).thenReturn(Optional.of(original));

        var error = assertThrows(com.careLink.backend.exception.ApiException.class,
                () -> service.book(principal, new PatientBookingRequest(UUID.randomUUID(), null, 7L)));

        assertEquals(409, error.getStatus().value());
    }

    @Test
    void emergencyOrUnfinishedTriageCannotBeUsedForBooking() {
        AiConsultation emergency = completedTriage(7L, "EMERGENCY", "Emergency Department");
        when(consultations.findOwnedForUpdate(7L, "patient-uid")).thenReturn(Optional.of(emergency));
        AiConsultation active = new AiConsultation(patientRecord);
        ReflectionTestUtils.setField(active, "id", 8L);
        when(consultations.findOwnedForUpdate(8L, "patient-uid")).thenReturn(Optional.of(active));

        for (long id : new long[] {7L, 8L}) {
            var error = assertThrows(com.careLink.backend.exception.ApiException.class,
                    () -> service.book(principal, new PatientBookingRequest(UUID.randomUUID(), null, id)));
            assertEquals(409, error.getStatus().value());
        }
        verify(slots, never()).findByIdForBooking(any());
    }

    @Test
    void bookingWithoutTriageStillRequiresAVisitReason() {
        var error = assertThrows(com.careLink.backend.exception.ApiException.class,
                () -> service.book(principal, new PatientBookingRequest(UUID.randomUUID(), " ", null)));

        assertEquals(400, error.getStatus().value());
    }

    private AiConsultation completedTriage(Long id, String urgency, String specialist) {
        AiConsultation triage = new AiConsultation(patientRecord);
        ReflectionTestUtils.setField(triage, "id", id);
        triage.recordResult(urgency, "Itchy rash for two weeks.", "Book a routine appointment.", specialist);
        when(consultations.findByIdAndPatientAppUserFirebaseUid(id, "patient-uid")).thenReturn(Optional.of(triage));
        return triage;
    }

    private void bookableSlot(Clinic clinic, AppointmentSlot slot) {
        when(slots.findByIdForBooking(slot.getId())).thenReturn(Optional.of(slot));
        when(clinicPatients.findByClinicIdAndIcNumber(clinic.getId(), "900101-14-1001")).thenReturn(Optional.empty());
        when(clinicPatients.save(any(ClinicPatient.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(appointments.hasPatientRecordOverlap(eq(21L), eq(slot.getDate()), any(), any())).thenReturn(false);
        when(appointments.maxQueueNumber(clinic.getId(), slot.getDate())).thenReturn(0);
        when(appointments.save(any(Appointment.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static AppointmentSlot slot(Clinic clinic, LocalDate date, int hour) {
        return new AppointmentSlot(clinic, date, LocalTime.of(hour, 0), LocalTime.of(hour, 30),
                "Dr. Clinic", 2, "General consultation", true);
    }

    private Appointment captureAppointment() {
        var captor = org.mockito.ArgumentCaptor.forClass(Appointment.class);
        verify(appointments).save(captor.capture());
        return captor.getValue();
    }

    private Clinic verifiedClinic() {
        return verifiedClinic("General Practice");
    }

    private Clinic verifiedClinic(String... specialities) {
        Clinic clinic = new Clinic("Clinic-created", "REG-" + UUID.randomUUID(), "+6012", "clinic@example.com",
                "Address", "Kuala Lumpur", "Kuala Lumpur", "50000", List.of(specialities),
                "Description", "Mon-Fri", "credential.pdf");
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        return clinic;
    }
}
