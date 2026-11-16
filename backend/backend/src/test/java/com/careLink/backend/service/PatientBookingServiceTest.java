package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.AttendanceQrResponse;
import com.careLink.backend.dto.PatientBookingRequest;
import com.careLink.backend.dto.PatientBookingResponse;
import com.careLink.backend.dto.PatientRescheduleRequest;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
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
    AppointmentReminderRepository reminders = mock(AppointmentReminderRepository.class);
    ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
    DoctorProfileRepository doctorProfiles = mock(DoctorProfileRepository.class);
    List<ClinicStaff> listedDoctors = new java.util.ArrayList<>();
    List<DoctorProfile> listedProfiles = new java.util.ArrayList<>();
    PatientBookingService service = new PatientBookingService(slots, appointments, patientRecords, clinicPatients,
            consultations, attendanceQr, schedule, reminders, staff, doctorProfiles);
    ClinicPrincipal principal = new ClinicPrincipal("patient-uid", "patient@example.com");
    PatientRecord patientRecord = mock(PatientRecord.class);
    AppUser appUser = mock(AppUser.class);

    @BeforeEach
    void activePatient() {
        when(schedule.allowed(any(), any(), any())).thenAnswer(call -> call.getArgument(0));
        when(staff.findListedDoctors()).thenReturn(listedDoctors);
        when(doctorProfiles.findByUserIdIn(any())).thenReturn(listedProfiles);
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
    void listsEveryDoctorWithQualificationsAndPutsBookableDoctorsFirst() {
        Clinic clinic = verifiedClinic();
        LocalDate date = LocalDate.now().plusDays(2);
        ClinicStaff busy = doctor(clinic, "Paediatrics", false);
        ClinicStaff open = doctor(clinic, "Dermatology", true);
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(List.of(
                slot(open, date, 9), slot(open, date, 10)));

        var result = service.doctors(principal, date, date.plusDays(7), null, null, null);

        assertEquals(List.of(open.getId(), busy.getId()), result.stream().map(doctor -> doctor.id()).toList());
        assertEquals(2, result.getFirst().availableSlotCount());
        assertEquals("Dermatology", result.getFirst().speciality());
        assertEquals("MBBS", result.getFirst().qualification());
        assertTrue(result.getFirst().mmcVerified());
        assertEquals(LocalTime.of(9, 0), result.getFirst().nextAvailableTime());
        assertEquals(clinic.getId(), result.getFirst().clinic().id());
        assertEquals(0, result.getLast().availableSlotCount());
        assertNull(result.getLast().nextAvailableDate());
        assertNull(result.getLast().qualification());
        assertFalse(result.getLast().mmcVerified());
    }

    @Test
    void aSlotMoreThanThirtyDaysAheadCannotBeBooked() {
        Clinic clinic = verifiedClinic();
        LocalDate tooFar = LocalDate.now(ZoneId.of("Asia/Kuala_Lumpur")).plusDays(31);
        AppointmentSlot slot = slot(clinic, tooFar, 9);
        when(slots.findByIdForBooking(slot.getId())).thenReturn(Optional.of(slot));

        ApiException error = assertThrows(ApiException.class,
                () -> service.book(principal, new PatientBookingRequest(slot.getId(), "Check-up", null)));

        assertEquals(409, error.getStatus().value());
        assertTrue(error.getMessage().contains("30 days ahead"));
        verify(appointments, never()).save(any());
    }

    @Test
    void patientsOnlySeeSlotsUpToThirtyDaysAhead() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kuala_Lumpur"));

        service.doctors(principal, today, today.plusDays(60), null, null, null);

        verify(slots).findAvailableForPatients(eq(today), eq(today.plusDays(30)), any(), any());
        assertThrows(ApiException.class, () -> service.doctors(principal, today.plusDays(31), today.plusDays(40), null, null, null));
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
        assertEquals("WAITING", result.status());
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
    void aBookingMovedToANewTimeStaysConfirmedWithANewQrAndClearsItsReminders() {
        Clinic clinic = verifiedClinic();
        LocalDate date = LocalDate.now().plusDays(2);
        AppointmentSlot oldSlot = new AppointmentSlot(clinic, date, LocalTime.of(9, 0), LocalTime.of(9, 30),
                "Dr. Clinic", 1, "General consultation", true);
        AppointmentSlot newSlot = new AppointmentSlot(clinic, date.plusDays(1), LocalTime.of(10, 0), LocalTime.of(10, 30),
                "Dr. Clinic", 1, "General consultation", true);
        oldSlot.book();
        Appointment appointment = new Appointment(clinic, mock(ClinicPatient.class), oldSlot, "Dr. Clinic", date,
                oldSlot.getStartTime(), oldSlot.getEndTime(), "ONLINE", "Persistent cough", 1, null);
        Instant issuedForOldTime = Instant.now().minusSeconds(60);
        ReflectionTestUtils.setField(appointment, "attendanceQrIssuedAt", issuedForOldTime);
        when(appointments.findPatientAppointmentForUpdate(appointment.getId(), "patient-uid"))
                .thenReturn(Optional.of(appointment));
        when(slots.findByIdForBooking(oldSlot.getId())).thenReturn(Optional.of(oldSlot));
        when(slots.findByIdForBooking(newSlot.getId())).thenReturn(Optional.of(newSlot));
        when(attendanceQr.patientQr(appointment)).thenReturn(new AttendanceQrResponse("PENDING_APPROVAL", null,
                Instant.now(), Instant.now().plusSeconds(3600), null, "Pending"));

        var result = service.reschedule(principal, appointment.getId(), new PatientRescheduleRequest(newSlot.getId()));

        assertEquals("WAITING", result.status());
        assertEquals(newSlot.getDate(), result.date());
        assertTrue(appointment.getAttendanceQrIssuedAt().isAfter(issuedForOldTime), "A new QR replaces the one for the old time.");
        assertNull(appointment.getReviewedAt());
        assertEquals(0, oldSlot.getBookedCount());
        assertEquals(1, newSlot.getBookedCount());
        verify(reminders).deleteByAppointmentId(appointment.getId());
    }

    @Test
    void checkedInCancelledAndStartedAppointmentsCannotBeRescheduled() {
        Clinic clinic = verifiedClinic();
        AppointmentSlot oldSlot = new AppointmentSlot(clinic, LocalDate.now().plusDays(2), LocalTime.of(9, 0),
                LocalTime.of(9, 30), "Dr. Clinic", 1, "General consultation", true);
        UUID target = UUID.randomUUID();

        Appointment checkedIn = new Appointment(clinic, mock(ClinicPatient.class), oldSlot, "Dr. Clinic", oldSlot.getDate(),
                oldSlot.getStartTime(), oldSlot.getEndTime(), "ONLINE", "Cough", 1, null);
        checkedIn.approve(mock(AppUser.class));
        checkedIn.checkIn(mock(AppUser.class), Instant.now());
        Appointment cancelled = new Appointment(clinic, mock(ClinicPatient.class), oldSlot, "Dr. Clinic", oldSlot.getDate(),
                oldSlot.getStartTime(), oldSlot.getEndTime(), "ONLINE", "Cough", 2, null);
        cancelled.cancel();
        AppointmentSlot pastSlot = new AppointmentSlot(clinic, LocalDate.now().minusDays(1), LocalTime.of(9, 0),
                LocalTime.of(9, 30), "Dr. Clinic", 1, "General consultation", true);
        Appointment started = new Appointment(clinic, mock(ClinicPatient.class), pastSlot, "Dr. Clinic", pastSlot.getDate(),
                pastSlot.getStartTime(), pastSlot.getEndTime(), "ONLINE", "Cough", 3, null);

        for (Appointment appointment : List.of(checkedIn, cancelled, started)) {
            when(appointments.findPatientAppointmentForUpdate(appointment.getId(), "patient-uid"))
                    .thenReturn(Optional.of(appointment));
            ApiException refused = assertThrows(ApiException.class,
                    () -> service.reschedule(principal, appointment.getId(), new PatientRescheduleRequest(target)));
            assertEquals(409, refused.getStatus().value());
        }
        verify(slots, never()).findByIdForBooking(target);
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
        Appointment appointment = checkedIn(clinic, LocalDate.now(ZoneId.of("Asia/Kuala_Lumpur")));

        assertTrue(service.appointment(principal, appointment.getId()).upcoming());
    }

    @Test
    void unfinishedVisitFromAnEarlierDayIsNoLongerUpcoming() {
        Clinic clinic = verifiedClinic();
        Appointment appointment = checkedIn(clinic, LocalDate.now(ZoneId.of("Asia/Kuala_Lumpur")).minusDays(1));

        assertFalse(service.appointment(principal, appointment.getId()).upcoming());
    }

    private Appointment checkedIn(Clinic clinic, LocalDate date) {
        Appointment appointment = online(clinic, mock(ClinicPatient.class), date);
        appointment.approve(new AppUser("admin", "clinic@example.com", "Admin", "+6012"));
        appointment.checkIn(new AppUser("admin", "clinic@example.com", "Admin", "+6012"), Instant.now());
        when(appointments.findPatientAppointment(appointment.getId(), "patient-uid")).thenReturn(Optional.of(appointment));
        when(attendanceQr.patientQr(appointment)).thenReturn(qrUntil(Instant.now().minusSeconds(3600)));
        return appointment;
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
    void triageSpecialtyDoctorsAreRecommendedBeforeEarlierGeneralDoctors() {
        LocalDate date = LocalDate.now().plusDays(2);
        ClinicStaff general = doctor(verifiedClinic(), "General Practice", true);
        ClinicStaff skin = doctor(verifiedClinic(), "Dermatology", true);
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(List.of(
                slot(general, date, 9), slot(skin, date, 15)));
        completedTriage(7L, "ROUTINE", "Dermatology");

        var result = service.doctors(principal, date, date.plusDays(7), 7L, null, null);

        assertEquals(skin.getId(), result.getFirst().id());
        assertEquals("Dermatology", result.getFirst().recommendedFor());
        assertNull(result.getLast().recommendedFor());
    }

    @Test
    void triageSpecialtiesAreTranslatedToTheDoctorSpecialtyNames() {
        LocalDate date = LocalDate.now().plusDays(2);
        ClinicStaff general = doctor(verifiedClinic(), "General Practice", true);
        ClinicStaff gynaecologist = doctor(verifiedClinic(), "Obstetrics & Gynaecology", true);
        ClinicStaff family = doctor(verifiedClinic(), "Family Medicine", true);
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(List.of(
                slot(general, date, 9), slot(gynaecologist, date, 10), slot(family, date, 11)));

        completedTriage(7L, "ROUTINE", "Women's Health");
        var womens = service.doctors(principal, date, date.plusDays(7), 7L, null, null);
        assertEquals(gynaecologist.getId(), womens.getFirst().id());
        assertEquals(1, womens.stream().filter(doctor -> doctor.recommendedFor() != null).count());

        completedTriage(8L, "ROUTINE", "General Practitioner");
        var older = service.doctors(principal, date, date.plusDays(7), 8L, null, null);
        assertEquals("General Practice", older.getFirst().recommendedFor());
        assertEquals(2, older.stream().filter(doctor -> doctor.recommendedFor() != null).count());
    }

    @Test
    void generalPracticeIsRecommendedWhenNoDoctorTreatsTheTriageSpecialty() {
        LocalDate date = LocalDate.now().plusDays(2);
        ClinicStaff general = doctor(verifiedClinic(), "General Practice", true);
        ClinicStaff skin = doctor(verifiedClinic(), "Dermatology", true);
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(List.of(
                slot(skin, date, 9), slot(general, date, 10)));
        completedTriage(7L, "ROUTINE", "ENT");

        var result = service.doctors(principal, date, date.plusDays(7), 7L, null, null);

        assertEquals(general.getId(), result.getFirst().id());
        assertEquals("General Practice", result.getFirst().recommendedFor());
        assertNull(result.getLast().recommendedFor());
    }

    @Test
    void atMostFiveDoctorsWithOpenSlotsAreRecommended() {
        LocalDate date = LocalDate.now().plusDays(2);
        List<AppointmentSlot> available = new java.util.ArrayList<>();
        for (int hour = 8; hour < 15; hour++) available.add(slot(doctor(verifiedClinic(), "Cardiology", true), date, hour));
        ClinicStaff fullyBooked = doctor(verifiedClinic(), "Cardiology", true);
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(available);
        completedTriage(7L, "URGENT", "Cardiology");

        var result = service.doctors(principal, date, date.plusDays(7), 7L, null, null);

        assertEquals(8, result.size());
        assertEquals(5, result.stream().filter(doctor -> doctor.recommendedFor() != null).count());
        assertEquals(fullyBooked.getId(), result.getLast().id());
    }

    // Patient in central Kuala Lumpur; the Bangsar clinic is 3.7 km away in a straight line, Puchong 16.1 km.
    static final double PATIENT_LAT = 3.1478, PATIENT_LON = 101.6953;

    @Test
    void nearestBookableDoctorComesFirstAndShowsTheDistance() {
        LocalDate date = LocalDate.now().plusDays(2);
        ClinicStaff far = doctor(clinicAt(3.0267, 101.6166), "General Practice", true);
        ClinicStaff near = doctor(clinicAt(3.1284, 101.6682), "General Practice", true);
        ClinicStaff unknown = doctor(verifiedClinic(), "General Practice", true);
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(List.of(
                slot(unknown, date, 8), slot(far, date, 9), slot(near, date, 15)));

        var result = service.doctors(principal, date, date.plusDays(7), null, PATIENT_LAT, PATIENT_LON);

        assertEquals(List.of(near.getId(), far.getId(), unknown.getId()), result.stream().map(doctor -> doctor.id()).toList());
        assertEquals(3.7, result.getFirst().distanceKm());
        assertEquals(16.1, result.get(1).distanceKm());
        assertNull(result.getLast().distanceKm());
    }

    @Test
    void withoutLocationTheSoonestDoctorComesFirstAndNoDistanceIsShown() {
        LocalDate date = LocalDate.now().plusDays(2);
        ClinicStaff far = doctor(clinicAt(3.0267, 101.6166), "General Practice", true);
        ClinicStaff near = doctor(clinicAt(3.1284, 101.6682), "General Practice", true);
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(List.of(
                slot(far, date, 9), slot(near, date, 15)));

        var result = service.doctors(principal, date, date.plusDays(7), null, null, null);

        assertEquals(far.getId(), result.getFirst().id());
        assertTrue(result.stream().allMatch(doctor -> doctor.distanceKm() == null));
    }

    @Test
    void triageSpecialtyComesBeforeDistanceThenNearestFirst() {
        LocalDate date = LocalDate.now().plusDays(2);
        ClinicStaff nearGeneral = doctor(clinicAt(3.1478, 101.6953), "General Practice", true);
        ClinicStaff farSkin = doctor(clinicAt(3.0267, 101.6166), "Dermatology", true);
        ClinicStaff nearSkin = doctor(clinicAt(3.1284, 101.6682), "Dermatology", true);
        ClinicStaff busyNearSkin = doctor(clinicAt(3.1478, 101.6953), "Dermatology", true);
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(List.of(
                slot(nearGeneral, date, 8), slot(farSkin, date, 9), slot(nearSkin, date, 15)));
        completedTriage(7L, "ROUTINE", "Dermatology");

        var result = service.doctors(principal, date, date.plusDays(7), 7L, PATIENT_LAT, PATIENT_LON);

        assertEquals(List.of(nearSkin.getId(), farSkin.getId(), nearGeneral.getId(), busyNearSkin.getId()),
                result.stream().map(doctor -> doctor.id()).toList());
        assertEquals(2, result.stream().filter(doctor -> doctor.recommendedFor() != null).count());
    }

    @Test
    void anUrgentAssessmentPutsTheSoonestDoctorBeforeTheNearest() {
        LocalDate date = LocalDate.now().plusDays(2);
        ClinicStaff nearLater = doctor(clinicAt(3.1284, 101.6682), "General Practice", true);
        ClinicStaff farSooner = doctor(clinicAt(3.0267, 101.6166), "General Practice", true);
        when(slots.findAvailableForPatients(any(), any(), any(), any())).thenReturn(List.of(
                slot(nearLater, date.plusDays(3), 9), slot(farSooner, date, 16)));

        completedTriage(7L, "URGENT", "General Practice");
        var urgent = service.doctors(principal, date, date.plusDays(7), 7L, PATIENT_LAT, PATIENT_LON);
        completedTriage(8L, "ROUTINE", "General Practice");
        var routine = service.doctors(principal, date, date.plusDays(7), 8L, PATIENT_LAT, PATIENT_LON);

        assertEquals(List.of(farSooner.getId(), nearLater.getId()), urgent.stream().map(doctor -> doctor.id()).toList());
        assertEquals(List.of(nearLater.getId(), farSooner.getId()), routine.stream().map(doctor -> doctor.id()).toList());
    }

    @Test
    void rejectsAnImpossibleLocation() {
        LocalDate date = LocalDate.now().plusDays(2);
        ApiException error = assertThrows(ApiException.class,
                () -> service.doctors(principal, date, date.plusDays(7), null, 95.0, 101.0));
        assertEquals(400, error.getStatus().value());
    }

    @Test
    void rescheduleToADifferentDoctorIsRefusedAndKeepsTheBooking() {
        Clinic clinic = verifiedClinic();
        LocalDate date = LocalDate.now().plusDays(2);
        AppointmentSlot oldSlot = new AppointmentSlot(clinic, date, LocalTime.of(9, 0), LocalTime.of(9, 30),
                "Dr. Clinic", 1, "General consultation", true);
        AppointmentSlot otherDoctor = new AppointmentSlot(clinic, date, LocalTime.of(10, 0), LocalTime.of(10, 30),
                "Dr. Other", 1, "General consultation", true);
        oldSlot.book();
        Appointment appointment = new Appointment(clinic, mock(ClinicPatient.class), oldSlot, "Dr. Clinic", date,
                oldSlot.getStartTime(), oldSlot.getEndTime(), "ONLINE", "Cough", 1, null);
        when(appointments.findPatientAppointmentForUpdate(appointment.getId(), "patient-uid"))
                .thenReturn(Optional.of(appointment));
        when(slots.findByIdForBooking(oldSlot.getId())).thenReturn(Optional.of(oldSlot));
        when(slots.findByIdForBooking(otherDoctor.getId())).thenReturn(Optional.of(otherDoctor));

        ApiException refused = assertThrows(ApiException.class, () -> service.reschedule(principal,
                appointment.getId(), new PatientRescheduleRequest(otherDoctor.getId())));

        assertEquals("Choose a new time with the same doctor.", refused.getMessage());
        assertEquals(oldSlot, appointment.getSlot());
        assertEquals(1, oldSlot.getBookedCount());
        assertEquals(0, otherDoctor.getBookedCount());
    }

    @Test
    void bookingFromTriageUsesTheStoredResultAsVisitReasonAndLinksTheSession() {
        Clinic clinic = verifiedClinic("Dermatology");
        LocalDate date = LocalDate.now().plusDays(2);
        AppointmentSlot slot = slot(clinic, date, 9);
        AiConsultation triage = completedTriage(7L, "ROUTINE", "Dermatology");
        when(consultations.findOwnedForUpdate(7L, "patient-uid")).thenReturn(Optional.of(triage));
        when(appointments.findFirstByTriageConsultationIdAndStatusNotIn(7L, List.of("CANCELLED", "REJECTED", "NO_SHOW"))).thenReturn(Optional.empty());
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
        when(appointments.findFirstByTriageConsultationIdAndStatusNotIn(7L, List.of("CANCELLED", "REJECTED", "NO_SHOW"))).thenReturn(Optional.of(original));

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
        when(appointments.findFirstByTriageConsultationIdAndStatusNotIn(7L, List.of("CANCELLED", "REJECTED", "NO_SHOW"))).thenReturn(Optional.of(original));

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

    private ClinicStaff doctor(Clinic clinic, String speciality, boolean verified) {
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(UUID.randomUUID());
        when(user.getFullName()).thenReturn("Dr. " + speciality);
        ClinicStaff doctor = new ClinicStaff(user, clinic, "DOCTOR");
        DoctorProfile profile = new DoctorProfile(user, "MMC-" + UUID.randomUUID(), speciality);
        if (verified) {
            ReflectionTestUtils.setField(profile, "mmcVerificationStatus", "VERIFIED");
            ReflectionTestUtils.setField(profile, "mmcQualification", "MBBS");
        }
        listedDoctors.add(doctor);
        listedProfiles.add(profile);
        return doctor;
    }

    private AppointmentSlot slot(ClinicStaff doctor, LocalDate date, int hour) {
        return new AppointmentSlot(doctor.getClinic(), doctor, date, LocalTime.of(hour, 0), LocalTime.of(hour, 30),
                "Dr. Listed", 1, "General consultation", true);
    }

    private Clinic verifiedClinic() {
        return verifiedClinic("General Practice");
    }

    private Clinic clinicAt(double latitude, double longitude) {
        Clinic clinic = verifiedClinic();
        clinic.setLocation(latitude, longitude);
        return clinic;
    }

    private Clinic verifiedClinic(String... specialities) {
        Clinic clinic = new Clinic("Clinic-created", "REG-" + UUID.randomUUID(), "+6012", "clinic@example.com",
                "Address", "Kuala Lumpur", "Kuala Lumpur", "50000", List.of(specialities),
                "Description", "Mon-Fri", "credential.pdf");
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        return clinic;
    }
}
