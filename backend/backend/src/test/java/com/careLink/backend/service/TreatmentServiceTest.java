package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.PrescriptionRequest;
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
    TreatmentService service = new TreatmentService(treatments, staff, appointments);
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
        appointment.approve(user);
        when(appointments.findByIdAndClinicIdAndDoctorStaffId(appointment.getId(), clinic.getId(), doctor.getId()))
                .thenReturn(Optional.of(appointment));
    }

    @Test
    void calculatesMedicationAndFinalPricesFromServerCatalog() {
        TreatmentRequest request = request(List.of(
                new PrescriptionRequest("PCM500", "1 tablet twice daily", 10),
                new PrescriptionRequest("CET10", "1 tablet at night", 5)));

        TreatmentResponse response = service.create(principal, request);

        assertEquals(new BigDecimal("9.00"), response.medicationSubtotal());
        assertEquals(new BigDecimal("59.00"), response.totalAmount());
        assertEquals("COMPLETED", appointment.getStatus());
    }

    @Test
    void rejectsDosageThatIsNotAllowedForMedication() {
        TreatmentRequest request = request(List.of(new PrescriptionRequest("PCM500", "Take whenever", 10)));
        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));
        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("valid dosage"));
    }

    @Test
    void rejectsDuplicateMedicationLines() {
        TreatmentRequest request = request(List.of(
                new PrescriptionRequest("PCM500", "1 tablet once daily", 2),
                new PrescriptionRequest("PCM500", "1 tablet twice daily", 3)));
        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));
        assertTrue(error.getMessage().contains("only be added once"));
    }

    @Test
    void rejectsPatientAssignedToAnotherDoctor() {
        TreatmentRequest request = new TreatmentRequest(appointment.getId(), "PT-10582", "Aisha Lim", "Dr. Aisha Rahman",
                LocalDate.of(2026, 9, 6), "Viral fever", "Rest", new BigDecimal("50.00"),
                List.of(new PrescriptionRequest("PCM500", "1 tablet once daily", 2)));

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
    }

    private TreatmentRequest request(List<PrescriptionRequest> prescriptions) {
        return new TreatmentRequest(appointment.getId(), "PT-10582", "Aisha Lim", "Dr. Daniel Lee", LocalDate.of(2026, 9, 6),
                "Viral fever", "Rest and hydrate", new BigDecimal("50.00"), prescriptions);
    }
}
