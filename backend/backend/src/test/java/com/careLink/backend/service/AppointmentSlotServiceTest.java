package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.AppointmentSlotRequest;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppointmentSlotRepository;
import com.careLink.backend.repository.ClinicStaffRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AppointmentSlotServiceTest {
    AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
    ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
    AppointmentSlotService service = new AppointmentSlotService(slots, staff);
    ClinicPrincipal principal = new ClinicPrincipal("uid", "clinic@example.com");
    AppUser user = new AppUser("uid", "clinic@example.com", "Admin", "+6012");
    Clinic clinic = new Clinic("Clinic", "REG-1", "+6012", "clinic@example.com", "Address", "City", "State", "50000",
            List.of("General Practice"), "Description", "Mon-Fri", "clinics/uid/credentials/doc.pdf");

    @BeforeEach
    void verifiedMembership() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        when(staff.findByUserFirebaseUid("uid")).thenReturn(Optional.of(new ClinicStaff(user, clinic)));
    }

    @Test
    void rejectsSlotsLongerThanThirtyMinutes() {
        AppointmentSlotRequest request = request("Dr. Aisha Rahman", LocalTime.of(9, 0), LocalTime.of(9, 31));
        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));
        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("30 minutes"));
    }

    @Test
    void rejectsDoctorOutsidePrototypeList() {
        AppointmentSlotRequest request = request("Dr. Unknown", LocalTime.of(9, 0), LocalTime.of(9, 30));
        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));
        assertEquals(400, error.getStatus().value());
        assertTrue(error.getMessage().contains("doctor list"));
    }

    @Test
    void rejectsOverlappingSlotForSameDoctor() {
        when(slots.hasOverlap(any(), any(), eq("Dr. Daniel Lee"), any(), any(), any())).thenReturn(true);
        AppointmentSlotRequest request = request("Dr. Daniel Lee", LocalTime.of(10, 0), LocalTime.of(10, 30));
        ApiException error = assertThrows(ApiException.class, () -> service.create(principal, request));
        assertEquals(409, error.getStatus().value());
        assertTrue(error.getMessage().contains("overlapping"));
    }

    private AppointmentSlotRequest request(String doctor, LocalTime start, LocalTime end) {
        return new AppointmentSlotRequest(LocalDate.of(2026, 9, 7), start, end, doctor, 2,
                "General consultation", true);
    }
}
