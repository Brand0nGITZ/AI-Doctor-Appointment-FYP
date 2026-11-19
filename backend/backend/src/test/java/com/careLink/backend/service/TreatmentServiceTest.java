package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.PrescriptionRequest;
import com.careLink.backend.dto.TreatmentMedicalReportRequest;
import com.careLink.backend.dto.TreatmentRequest;
import com.careLink.backend.dto.TreatmentResponse;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.ClinicStaffRepository;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.TreatmentRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TreatmentServiceTest {
    TreatmentRepository treatments = mock(TreatmentRepository.class);
    ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
    AppointmentRepository appointments = mock(AppointmentRepository.class);
    InvoiceService invoices = mock(InvoiceService.class);
    org.springframework.context.ApplicationEventPublisher events = mock(org.springframework.context.ApplicationEventPublisher.class);
    TreatmentService service = new TreatmentService(treatments, staff, appointments, invoices, events);
    ClinicPrincipal principal = new ClinicPrincipal("uid", "clinic@example.com");
    AppUser user = new AppUser("uid", "doctor@example.com", "Dr. Daniel Lee", "+6012");
    Clinic clinic = new Clinic("Clinic", "REG-TX", "+6012", "clinic@example.com", "Address", "City", "State", "50000",
            List.of("General Practice"), "Description", "Mon-Fri", "clinics/uid/credentials/doc.pdf");
    ClinicStaff doctor;
    Appointment appointment;

    @BeforeEach
    void setup() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        doctor = new ClinicStaff(user, clinic, "DOCTOR");
        when(staff.findByUserFirebaseUid("uid")).thenReturn(Optional.of(doctor));
        when(treatments.save(any(Treatment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ClinicPatient patient = new ClinicPatient(clinic, "PT-10582", "Aisha Lim", "+60123456789",
                "900101-10-1234", LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        appointment = new Appointment(clinic, patient, null, doctor, "Dr. Daniel Lee", LocalDate.of(2026, 9, 6),
                LocalTime.of(10, 0), LocalTime.of(10, 15), "ONLINE", "Fever", 1, null);
        appointment.checkIn(user, java.time.Instant.now());
        when(appointments.findByIdAndClinicIdAndDoctorStaffId(appointment.getId(), clinic.getId(), doctor.getId()))
                .thenReturn(Optional.of(appointment));
    }

    @Test
    void calculatesMedicationAndFinalPricesFromServerCatalog() {
        TreatmentRequest request = request(List.of(
                new PrescriptionRequest("PCM500", "1 tablet twice daily", 10, null),
                new PrescriptionRequest("CET10", "1 tablet at night", 5, null)));

        TreatmentResponse response = service.create(principal, request);

        assertEquals(new BigDecimal("9.00"), response.medicationSubtotal());
        assertEquals(new BigDecimal("59.00"), response.totalAmount());
        assertEquals("COMPLETED", appointment.getStatus());
        verify(invoices).createFor(any(Treatment.class));
    }

    @Test
    void consultationWithoutMedicineIsBilledForTheFeeOnly() {
        TreatmentRequest request = request(List.of());
        try (var validation = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            assertTrue(validation.getValidator().validate(request).isEmpty());
        }

        TreatmentResponse response = service.create(principal, request);

        assertEquals(new BigDecimal("0.00"), response.medicationSubtotal());
        assertEquals(new BigDecimal("50.00"), response.totalAmount());
        assertTrue(response.prescriptions().isEmpty());
    }

    @Test
    void paidTreatmentCannotBeEditedOrDeleted() {
        TreatmentResponse created = service.create(principal, request(List.of()));
        Treatment saved = savedTreatment();
        when(treatments.findByIdAndClinicIdAndDoctorStaffId(created.id(), clinic.getId(), doctor.getId()))
                .thenReturn(Optional.of(saved));
        doThrow(new ApiException(org.springframework.http.HttpStatus.CONFLICT, "paid"))
                .when(invoices).ensureEditable(saved);
        doThrow(new ApiException(org.springframework.http.HttpStatus.CONFLICT, "paid"))
                .when(invoices).deleteFor(saved);
        TreatmentRequest edit = new TreatmentRequest(appointment.getId(), "PT-10582", "Aisha Lim", "Dr. Daniel Lee",
                LocalDate.of(2026, 9, 6), "Changed", null, new BigDecimal("999.00"), List.of());

        assertThrows(ApiException.class, () -> service.update(principal, created.id(), edit));
        assertThrows(ApiException.class, () -> service.delete(principal, created.id()));

        assertEquals(new BigDecimal("50.00"), saved.getTotalAmount());
        verify(treatments, never()).delete(any());
    }

    @Test
    void editingUnpaidTreatmentResyncsItsInvoice() {
        TreatmentResponse created = service.create(principal, request(List.of()));
        Treatment saved = savedTreatment();
        when(treatments.findByIdAndClinicIdAndDoctorStaffId(created.id(), clinic.getId(), doctor.getId()))
                .thenReturn(Optional.of(saved));

        service.update(principal, created.id(), new TreatmentRequest(appointment.getId(), "PT-10582", "Aisha Lim",
                "Dr. Daniel Lee", LocalDate.of(2026, 9, 6), "Viral fever", null, new BigDecimal("70.00"), List.of()));

        assertEquals(new BigDecimal("70.00"), saved.getTotalAmount());
        var order = inOrder(invoices);
        order.verify(invoices).ensureEditable(saved);
        order.verify(invoices).syncAfterEdit(saved);
    }

    @Test
    void doctorWritesAndLaterEditsTheVisitsMedicalReportEvenAfterPayment() {
        TreatmentResponse created = service.create(principal, request(List.of()));
        Treatment saved = savedTreatment();
        when(treatments.findByIdAndClinicIdAndDoctorStaffId(created.id(), clinic.getId(), doctor.getId()))
                .thenReturn(Optional.of(saved));
        doThrow(new ApiException(org.springframework.http.HttpStatus.CONFLICT, "paid"))
                .when(invoices).ensureEditable(saved);
        assertNull(created.medicalReport());

        service.writeMedicalReport(principal, created.id(),
                new TreatmentMedicalReportRequest(" Fever for 3 days ", "Viral fever", "Rest and paracetamol"));
        var firstReport = saved.getMedicalReport();
        TreatmentResponse edited = service.writeMedicalReport(principal, created.id(),
                new TreatmentMedicalReportRequest("Fever for 3 days", "Dengue fever", "Monitor platelets"));

        assertEquals("Fever for 3 days", edited.medicalReport().symptoms());
        assertEquals("Dengue fever", edited.medicalReport().diagnosis());
        assertEquals("Monitor platelets", edited.medicalReport().treatmentReasons());
        assertSame(firstReport, saved.getMedicalReport());
    }

    @Test
    void requestedReportWaitsForTheDoctorUntilWrittenAndThenTellsThePatientOnce() {
        PatientRecord account = mock(PatientRecord.class);
        when(account.getId()).thenReturn(7L);
        appointment.getPatient().linkPatientRecord(account);
        TreatmentResponse created = service.create(principal, request(List.of()));
        Treatment saved = savedTreatment();
        when(treatments.findByIdAndClinicIdAndDoctorStaffId(created.id(), clinic.getId(), doctor.getId()))
                .thenReturn(Optional.of(saved));
        when(treatments.findByClinicIdAndDoctorStaffIdOrderByVisitDateDescCreatedAtDesc(clinic.getId(), doctor.getId()))
                .thenReturn(List.of(saved));
        java.time.Instant asked = java.time.Instant.parse("2026-11-19T02:00:00Z");
        saved.requestMedicalReport(asked);

        var waiting = service.waitingReportRequests(principal);
        assertEquals(1, waiting.size());
        assertEquals(java.time.Instant.parse("2026-11-26T02:00:00Z"), waiting.get(0).medicalReportDueAt());

        var report = new TreatmentMedicalReportRequest("Cough", "Flu", "Rest");
        service.writeMedicalReport(principal, created.id(), report);
        service.writeMedicalReport(principal, created.id(), report);

        assertTrue(service.waitingReportRequests(principal).isEmpty());
        var alert = org.mockito.ArgumentCaptor.forClass(AppointmentDecisionAlerts.Alert.class);
        verify(events, org.mockito.Mockito.times(1)).publishEvent(alert.capture());
        assertEquals(7L, alert.getValue().patientRecordId());
        assertEquals("Medical report ready", alert.getValue().title());
    }

    @Test
    void anotherDoctorsVisitCannotGetAMedicalReport() {
        var error = assertThrows(ApiException.class, () -> service.writeMedicalReport(principal,
                java.util.UUID.randomUUID(), new TreatmentMedicalReportRequest("Cough", "Flu", "Rest")));
        assertEquals(org.springframework.http.HttpStatus.NOT_FOUND, error.getStatus());
    }

    private Treatment savedTreatment() {
        var captor = org.mockito.ArgumentCaptor.forClass(Treatment.class);
        verify(treatments).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void rejectsDosageThatIsNotAllowedForMedication() {
        TreatmentRequest request = request(List.of(new PrescriptionRequest("PCM500", "Take whenever", 10, null)));
        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));
        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("valid dosage"));
    }

    @Test
    void rejectsDuplicateMedicationLines() {
        TreatmentRequest request = request(List.of(
                new PrescriptionRequest("PCM500", "1 tablet once daily", 2, null),
                new PrescriptionRequest("PCM500", "1 tablet twice daily", 3, null)));
        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));
        assertTrue(error.getMessage().contains("only be added once"));
    }

    @Test
    void doctorsReminderTimesAreKeptEarliestFirst() {
        service.create(principal, request(List.of(new PrescriptionRequest("PCM500", "1 tablet twice daily", 10,
                List.of(LocalTime.of(21, 30), LocalTime.of(9, 30))))));

        assertEquals(List.of(LocalTime.of(9, 30), LocalTime.of(21, 30)),
                savedTreatment().getPrescriptions().get(0).getReminderTimes());
    }

    @Test
    void reminderTimesMustMatchHowOftenTheMedicineIsTaken() {
        ApiException tooFew = assertThrows(ApiException.class, () -> service.create(principal, request(List.of(
                new PrescriptionRequest("PCM500", "1 tablet twice daily", 10, List.of(LocalTime.of(9, 30)))))));
        assertEquals("Enter 2 reminder times for Paracetamol 500 mg.", tooFew.getMessage());

        ApiException same = assertThrows(ApiException.class, () -> service.create(principal, request(List.of(
                new PrescriptionRequest("PCM500", "1 tablet twice daily", 10, List.of(LocalTime.of(9, 30), LocalTime.of(9, 30)))))));
        assertEquals("Each reminder time for Paracetamol 500 mg must be different.", same.getMessage());

        ApiException whenNeeded = assertThrows(ApiException.class, () -> service.create(principal, request(List.of(
                new PrescriptionRequest("PCM500", "1 tablet when required", 10, List.of(LocalTime.of(9, 30)))))));
        assertEquals("Paracetamol 500 mg is taken when needed, so it has no reminder times.", whenNeeded.getMessage());
    }

    @Test
    void rejectsPatientAssignedToAnotherDoctor() {
        TreatmentRequest request = new TreatmentRequest(appointment.getId(), "PT-10582", "Aisha Lim", "Dr. Aisha Rahman",
                LocalDate.of(2026, 9, 6), "Viral fever", "Rest", new BigDecimal("50.00"),
                List.of(new PrescriptionRequest("PCM500", "1 tablet once daily", 2, null)));

        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));

        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("doctor account"));
    }

    @Test
    void treatmentCatalogUsesOnlyTheActiveQueuePatient() {
        appointment.startConsultation();

        var catalog = service.catalog(principal, appointment.getId());

        assertEquals(1, catalog.patients().size());
        assertEquals(appointment.getId(), catalog.patients().getFirst().appointmentId());
        assertEquals(appointment.getDate(), catalog.patients().getFirst().appointmentDate());
        assertEquals(appointment.getVisitReason(), catalog.patients().getFirst().visitReason());
        assertTrue(catalog.medications().size() >= 10);
        assertTrue(catalog.medications().stream().anyMatch(medication -> "OMEP20".equals(medication.code())));
        assertTrue(catalog.medications().stream().anyMatch(medication -> medication.dosages().size() >= 4));
    }

    private TreatmentRequest request(List<PrescriptionRequest> prescriptions) {
        return new TreatmentRequest(appointment.getId(), "PT-10582", "Aisha Lim", "Dr. Daniel Lee", LocalDate.of(2026, 9, 6),
                "Viral fever", "Rest and hydrate", new BigDecimal("50.00"), prescriptions);
    }
}
