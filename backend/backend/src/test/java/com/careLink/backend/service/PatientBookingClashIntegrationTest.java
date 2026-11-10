package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.careLink.backend.dto.PatientBookingRequest;
import com.careLink.backend.dto.PatientBookingResponse;
import com.careLink.backend.dto.PatientRescheduleRequest;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

/** Runs the time-clash check against an in-memory database instead of a mocked repository. */
@SpringBootTest(properties = {"debug=false", "logging.level.root=WARN"})
@ActiveProfiles("test")
class PatientBookingClashIntegrationTest {
    private static final LocalDate DATE = LocalDate.now().plusDays(3);
    @Autowired PatientBookingService service;
    @Autowired AppUserRepository users;
    @Autowired PatientRecordRepository patients;
    @Autowired ClinicRepository clinics;
    @Autowired AppointmentSlotRepository slots;
    @Autowired ClinicStaffRepository staff;
    @Autowired DoctorProfileRepository doctorProfiles;
    @MockitoBean ClinicScheduleService schedule;

    @Test
    void sameTimeAtASecondClinicIsRefusedButBackToBackAndFreedTimesAreAllowed() {
        ClinicPrincipal patient = patient();
        var booked = book(patient, slot(clinic(), 9, 0, 9, 30));

        ApiException clash = assertThrows(ApiException.class, () -> book(patient, slot(clinic(), 9, 15, 9, 45)));
        assertEquals(409, clash.getStatus().value());
        assertDoesNotThrow(() -> book(patient, slot(clinic(), 9, 30, 10, 0)));

        service.cancel(patient, booked.appointmentId());
        assertDoesNotThrow(() -> book(patient, slot(clinic(), 9, 0, 9, 30)));
    }

    @Test
    void simultaneousBookingsAtTwoClinicsCannotBothSucceed() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 10; round++) {
                ClinicPrincipal patient = patient();
                AppointmentSlot one = slot(clinic(), 14, 0, 14, 30);
                AppointmentSlot two = slot(clinic(), 14, 0, 14, 30);
                CountDownLatch start = new CountDownLatch(1);
                Callable<Boolean> bookOne = () -> attempt(start, patient, one);
                Callable<Boolean> bookTwo = () -> attempt(start, patient, two);
                Future<Boolean> firstResult = pool.submit(bookOne);
                Future<Boolean> secondResult = pool.submit(bookTwo);
                start.countDown();

                int succeeded = List.of(firstResult.get(30, TimeUnit.SECONDS), secondResult.get(30, TimeUnit.SECONDS))
                        .stream().mapToInt(result -> result ? 1 : 0).sum();
                assertEquals(1, succeeded, "Exactly one of the two simultaneous bookings should succeed.");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rescheduleMovesTheBookingAndReleasesTheOldSlot() {
        BookedVisit visit = booked(10);
        AppointmentSlot target = slot(visit.clinic(), 11, 0, 11, 30);

        PatientBookingResponse moved = service.reschedule(visit.patient(), visit.bookingId(),
                new PatientRescheduleRequest(target.getId()));

        assertEquals(target.getId(), moved.slotId());
        assertEquals(LocalTime.of(11, 0), moved.startTime());
        assertEquals("WAITING", moved.status());
        assertEquals(0, slots.findById(visit.slot().getId()).orElseThrow().getBookedCount());
        assertEquals(1, slots.findById(target.getId()).orElseThrow().getBookedCount());
    }

    @Test
    void refusedRescheduleKeepsTheOriginalBooking() {
        BookedVisit visit = booked(12);
        AppointmentSlot taken = slot(visit.clinic(), 13, 0, 13, 30);
        book(patient(), taken);

        ApiException refused = assertThrows(ApiException.class, () -> service.reschedule(visit.patient(),
                visit.bookingId(), new PatientRescheduleRequest(taken.getId())));

        assertEquals(409, refused.getStatus().value());
        assertEquals(visit.slot().getId(), service.appointment(visit.patient(), visit.bookingId()).slotId());
        assertEquals(1, slots.findById(visit.slot().getId()).orElseThrow().getBookedCount());
        assertEquals(1, slots.findById(taken.getId()).orElseThrow().getBookedCount());
    }

    @Test
    void rescheduleCanOverlapTheOldTimeButNotAnotherBookingOrClinic() {
        BookedVisit visit = booked(15);
        AppointmentSlot otherClinic = slot(clinic(), 15, 15, 15, 45);
        AppointmentSlot overlapsOwnTime = slot(visit.clinic(), 15, 15, 15, 45);

        ApiException wrongClinic = assertThrows(ApiException.class, () -> service.reschedule(visit.patient(),
                visit.bookingId(), new PatientRescheduleRequest(otherClinic.getId())));
        assertEquals("Choose a new time at the same clinic.", wrongClinic.getMessage());
        assertDoesNotThrow(() -> service.reschedule(visit.patient(), visit.bookingId(),
                new PatientRescheduleRequest(overlapsOwnTime.getId())));

        book(visit.patient(), slot(clinic(), 16, 0, 16, 30));
        AppointmentSlot clash = slot(visit.clinic(), 16, 15, 16, 45);
        ApiException refused = assertThrows(ApiException.class, () -> service.reschedule(visit.patient(),
                visit.bookingId(), new PatientRescheduleRequest(clash.getId())));
        assertEquals("You already have an appointment during the selected time.", refused.getMessage());
    }

    @Test
    void doctorListAndDoctorSlotsUseTheRealQueries() {
        when(schedule.allowed(any(), any(), any())).thenAnswer(call -> call.getArgument(0));
        Clinic clinic = clinic();
        String id = UUID.randomUUID().toString();
        AppUser user = users.save(new AppUser(id, id + "@example.com", "Dr. Listed", "+6012"));
        ClinicStaff doctor = staff.save(new ClinicStaff(user, clinic, "DOCTOR"));
        doctorProfiles.save(new DoctorProfile(user, "MMC-" + id, "Cardiology"));
        AppointmentSlot own = slots.save(new AppointmentSlot(clinic, doctor, DATE, LocalTime.of(8, 0), LocalTime.of(8, 30),
                "Dr. Listed", 1, "General consultation", true));
        slot(clinic, 8, 0, 8, 30);
        ClinicPrincipal patient = patient();

        var listed = service.doctors(patient, DATE, DATE, null, null, null).stream()
                .filter(row -> row.id().equals(doctor.getId())).findFirst().orElseThrow();
        var open = service.slots(patient, doctor.getId(), DATE, DATE);

        assertEquals("Cardiology", listed.speciality());
        assertEquals(1, listed.availableSlotCount());
        assertEquals(List.of(own.getId()), open.stream().map(slot -> slot.id()).toList());
        assertEquals(doctor.getId(), open.getFirst().doctorId());
    }

    private BookedVisit booked(int hour) {
        ClinicPrincipal patient = patient();
        Clinic clinic = clinic();
        AppointmentSlot original = slot(clinic, hour, 0, hour, 30);
        return new BookedVisit(patient, clinic, original, book(patient, original).appointmentId());
    }

    private record BookedVisit(ClinicPrincipal patient, Clinic clinic, AppointmentSlot slot, UUID bookingId) {}

    private boolean attempt(CountDownLatch start, ClinicPrincipal patient, AppointmentSlot slot) throws InterruptedException {
        start.await();
        try {
            book(patient, slot);
            return true;
        } catch (ApiException refused) {
            assertEquals(409, refused.getStatus().value());
            return false;
        }
    }

    private PatientBookingResponse book(ClinicPrincipal patient, AppointmentSlot slot) {
        return service.book(patient, new PatientBookingRequest(slot.getId(), "Persistent cough", null));
    }

    private ClinicPrincipal patient() {
        String id = UUID.randomUUID().toString();
        AppUser user = users.save(new AppUser(id, id + "@example.com", "Test Patient", "+6012"));
        PatientRecord record = new PatientRecord(id.substring(0, 14), LocalDate.of(1990, 1, 1), "FEMALE", null, null);
        ReflectionTestUtils.setField(record, "appUser", user);
        patients.save(record);
        return new ClinicPrincipal(id, id + "@example.com");
    }

    private Clinic clinic() {
        String id = UUID.randomUUID().toString();
        Clinic clinic = new Clinic("Clinic", id, "+6012", id + "@example.com", "Address", "City", "State", "50000",
                List.of("General Practice"), null, "Mon-Sun", "credential.pdf");
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        return clinics.save(clinic);
    }

    private AppointmentSlot slot(Clinic clinic, int startHour, int startMinute, int endHour, int endMinute) {
        return slots.save(new AppointmentSlot(clinic, DATE, LocalTime.of(startHour, startMinute),
                LocalTime.of(endHour, endMinute), "Dr. Clinic", 1, "General consultation", true));
    }
}
