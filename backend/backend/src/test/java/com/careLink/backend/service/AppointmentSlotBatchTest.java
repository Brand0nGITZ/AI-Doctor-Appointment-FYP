package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.SlotBatchRequest;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentRepository;
import com.careLink.backend.repository.AppointmentSlotRepository;
import com.careLink.backend.repository.ClinicScheduleExceptionRepository;
import com.careLink.backend.repository.ClinicStaffRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Creating the same slots across a month, skipping closed days and times outside each day's hours. */
class AppointmentSlotBatchTest {
    // The clinic from the example: weekdays 9am-8pm, Saturday 9am-6pm, closed on Sunday.
    static final String HOURS = "Monday: 09:00-20:00; Tuesday: 09:00-20:00; Wednesday: 09:00-20:00; Thursday: 09:00-20:00; "
            + "Friday: 09:00-20:00; Saturday: 09:00-18:00; Sunday: Closed";
    static final String LUNCH = "Monday: 13:00-14:00; Tuesday: 13:00-14:00; Wednesday: 13:00-14:00; Thursday: 13:00-14:00; Friday: 13:00-14:00";
    static final ZoneId ZONE = ZoneId.of("Asia/Kuala_Lumpur");

    AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
    ClinicScheduleExceptionRepository exceptions = mock(ClinicScheduleExceptionRepository.class);
    ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
    ClinicAccessService access = mock(ClinicAccessService.class);
    ClinicPrincipal principal = new ClinicPrincipal("admin-uid", "clinic@example.com");
    Clinic clinic = new Clinic("Clinic", "REG-1", "+6012", "clinic@example.com", "Address", "City", "State", "50000",
            List.of("General Practice"), "Description", HOURS, "credential.pdf");
    ClinicStaff tan = new ClinicStaff(new AppUser("tan-uid", "tan@example.com", "Dr. Tan", "+6013"), clinic, "DOCTOR");
    ClinicStaff lim = new ClinicStaff(new AppUser("lim-uid", "lim@example.com", "Dr. Lim", "+6014"), clinic, "DOCTOR");
    // Next month, so every date is in the future.
    YearMonth month = YearMonth.now(ZONE).plusMonths(1);
    LocalDate first = month.atDay(1), last = month.atEndOfMonth();
    LocalDate holiday = first.with(TemporalAdjusters.firstInMonth(DayOfWeek.WEDNESDAY));
    List<AppointmentSlot> existing = new ArrayList<>();
    AppointmentRepository appointments = mock(AppointmentRepository.class);
    AppointmentSlotService service = new AppointmentSlotService(slots, staff, access,
            new ClinicScheduleService(exceptions, slots, access), appointments);

    @BeforeEach
    void setup() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        clinic.updateBreakHours(LUNCH);
        when(access.verifiedAdminClinic(principal)).thenReturn(clinic);
        when(staff.findByIdAndClinicIdAndStaffRole(tan.getId(), clinic.getId(), "DOCTOR")).thenReturn(Optional.of(tan));
        when(staff.findByIdAndClinicIdAndStaffRole(lim.getId(), clinic.getId(), "DOCTOR")).thenReturn(Optional.of(lim));
        when(slots.findByClinicIdAndDateBetweenOrderByDateAscStartTimeAsc(eq(clinic.getId()), any(), any())).thenReturn(existing);
        when(exceptions.findByClinicIdAndDateBetweenOrderByDateAsc(eq(clinic.getId()), any(), any())).thenReturn(List.of(
                new ClinicScheduleException(clinic, holiday, false, null, null, "Public holiday")));
    }

    private SlotBatchRequest.Entry entry(ClinicStaff doctor, int hour, int minute) {
        return new SlotBatchRequest.Entry(doctor.getId(), LocalTime.of(hour, minute), "General consultation");
    }

    @SuppressWarnings("unchecked")
    private List<AppointmentSlot> saved() {
        ArgumentCaptor<List<AppointmentSlot>> captor = ArgumentCaptor.forClass(List.class);
        verify(slots).saveAll(captor.capture());
        return captor.getValue();
    }

    private long count(DayOfWeek... days) {
        Set<DayOfWeek> wanted = Set.of(days);
        return first.datesUntil(last.plusDays(1)).filter(date -> wanted.contains(date.getDayOfWeek()) && !date.equals(holiday)).count();
    }

    @Test
    void aWholeMonthSkipsClosedDaysAndTimesOutsideEachDaysHours() {
        var result = service.createBatch(principal, new SlotBatchRequest(first, last,
                List.of(entry(tan, 9, 0), entry(tan, 18, 30), entry(lim, 9, 30))));

        long weekdays = count(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
        long saturdays = count(DayOfWeek.SATURDAY);
        // 18:30 fits weekdays (open until 20:00) but not Saturday (closes 18:00).
        assertEquals(weekdays * 3 + saturdays * 2, result.created());
        assertEquals(result.created(), saved().size());
        assertTrue(saved().stream().allMatch(slot -> slot.getEndTime().equals(slot.getStartTime().plusMinutes(20))));
        assertTrue(saved().stream().noneMatch(slot -> slot.getDate().equals(holiday) || slot.getDate().getDayOfWeek() == DayOfWeek.SUNDAY));
        assertTrue(saved().stream().filter(slot -> slot.getStartTime().equals(LocalTime.of(18, 30)))
                .noneMatch(slot -> slot.getDate().getDayOfWeek() == DayOfWeek.SATURDAY));
        assertTrue(result.skippedReasons().stream().anyMatch(reason -> reason.contains("clinic closed (Public holiday)")));
        assertTrue(result.skippedReasons().stream().anyMatch(reason -> reason.contains("18:30, Dr. Tan: outside opening hours 09:00–18:00")));
    }

    @Test
    void slotsDuringLunchAreSkippedOnlyOnDaysThatHaveLunch() {
        var result = service.createBatch(principal, new SlotBatchRequest(first, last, List.of(entry(tan, 13, 0))));

        // Weekdays have lunch 13:00-14:00; Saturday has none, so only Saturdays get the 13:00 slot.
        assertEquals(count(DayOfWeek.SATURDAY), result.created());
        assertTrue(result.skippedReasons().stream().anyMatch(reason -> reason.contains("during the lunch break 13:00–14:00")));
    }

    @Test
    void aDoctorsExistingSlotsAreRespected() {
        LocalDate monday = first.with(TemporalAdjusters.firstInMonth(DayOfWeek.MONDAY));
        existing.add(new AppointmentSlot(clinic, tan, monday, LocalTime.of(9, 20), LocalTime.of(9, 40), "Dr. Tan", 1, "Follow-up", true));

        var result = service.createBatch(principal, new SlotBatchRequest(monday, monday, List.of(entry(tan, 9, 0), entry(tan, 10, 0))));

        assertEquals(1, result.created());
        assertEquals(LocalTime.of(10, 0), saved().getFirst().getStartTime());
        assertTrue(result.skippedReasons().getFirst().contains("09:00, Dr. Tan: already has a slot within 10 minutes"));
    }

    @Test
    void aSlotTooCloseToTheDoctorsWalkInIsSkipped() {
        LocalDate monday = first.with(TemporalAdjusters.firstInMonth(DayOfWeek.MONDAY));
        ClinicPatient patient = new ClinicPatient(clinic, "PT-1", "Siti", "+60123456789", "900312-14-1002",
                LocalDate.of(1990, 3, 12), "FEMALE", null, null);
        Appointment walkIn = new Appointment(clinic, patient, null, tan, "Dr. Tan", monday, LocalTime.of(9, 40),
                LocalTime.of(10, 0), "WALK_IN", "Fever", 1, null);
        when(appointments.findOccupyingBetween(clinic.getId(), monday, monday)).thenReturn(List.of(walkIn));

        var result = service.createBatch(principal, new SlotBatchRequest(monday, monday, List.of(entry(tan, 10, 0), entry(tan, 10, 30))));

        assertEquals(1, result.created());
        assertEquals(LocalTime.of(10, 30), saved().getFirst().getStartTime());
        assertTrue(result.skippedReasons().getFirst().contains("10:00, Dr. Tan: already has a patient within 10 minutes"));
    }

    @Test
    void oneDoctorCanHaveTwoSlotsAnHour() {
        LocalDate monday = first.with(TemporalAdjusters.firstInMonth(DayOfWeek.MONDAY));

        var result = service.createBatch(principal, new SlotBatchRequest(monday, monday,
                List.of(entry(tan, 9, 0), entry(tan, 9, 30), entry(tan, 10, 0))));

        assertEquals(3, result.created());
        assertEquals(0, result.skipped());
    }

    @Test
    void theRangeMustStayWithinOneMonth() {
        ApiException error = assertThrows(ApiException.class, () -> service.createBatch(principal,
                new SlotBatchRequest(last, last.plusDays(1), List.of(entry(tan, 9, 0)))));

        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("within one month"));
        verify(slots, never()).saveAll(any());
    }

    @Test
    void startTimesMustBeOnTheHourOrHalfHour() {
        ApiException error = assertThrows(ApiException.class, () -> service.createBatch(principal,
                new SlotBatchRequest(first, last, List.of(entry(tan, 9, 15)))));

        assertEquals(400, error.getStatus().value());
        verify(slots, never()).saveAll(any());
    }

    @Test
    void theSameSlotTwiceIsRefused() {
        ApiException error = assertThrows(ApiException.class, () -> service.createBatch(principal,
                new SlotBatchRequest(first, last, List.of(entry(tan, 9, 0), entry(tan, 9, 0)))));

        assertTrue(error.getMessage().contains("twice"));
    }

    @Test
    void pastDatesCannotStartABatch() {
        LocalDate yesterday = LocalDate.now(ZONE).minusDays(1);

        assertThrows(ApiException.class, () -> service.createBatch(principal,
                new SlotBatchRequest(yesterday, yesterday, List.of(entry(tan, 9, 0)))));
    }
}
