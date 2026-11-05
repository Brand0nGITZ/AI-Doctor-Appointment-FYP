package com.careLink.backend.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.careLink.backend.entity.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/** Runs the manual check-in code query against a real database instead of a mocked repository. */
@SpringBootTest(properties = {"debug=false", "logging.level.root=WARN"})
@ActiveProfiles("test")
@Transactional
class AppointmentManualCodeLookupTest {
    @Autowired AppointmentRepository appointments;
    @Autowired ClinicRepository clinics;
    @Autowired ClinicPatientRepository patients;

    private Clinic clinic() {
        String suffix = UUID.randomUUID().toString();
        return clinics.save(new Clinic("Clinic " + suffix, "REG-" + suffix, "+6012", suffix + "@example.com", "Address", "City",
                "State", "50000", List.of("General Practice"), null, "Mon-Fri", "credential.pdf"));
    }

    private Appointment appointment(Clinic clinic) {
        ClinicPatient patient = patients.save(new ClinicPatient(clinic, "PT-" + UUID.randomUUID().toString().substring(0, 8), "Patient",
                "+6012", "900101-14-1001", LocalDate.of(1990, 1, 1), "FEMALE", null, null));
        return appointments.save(new Appointment(clinic, patient, null, "Dr. Lee", LocalDate.now(), LocalTime.NOON,
                LocalTime.of(12, 30), "ONLINE", "Fever", 1, null));
    }

    @Test
    void findsTheAppointmentByItsReferenceOnlyWithinTheClinic() {
        Clinic clinic = clinic();
        Appointment appointment = appointment(clinic);
        String prefix = appointment.getId().toString().substring(0, 8) + "%";

        List<Appointment> found = appointments.findByClinicIdAndIdPrefixForUpdate(clinic.getId(), prefix);

        assertEquals(List.of(appointment.getId()), found.stream().map(Appointment::getId).toList());
        assertTrue(appointments.findByClinicIdAndIdPrefixForUpdate(clinic().getId(), prefix).isEmpty());
    }
}
