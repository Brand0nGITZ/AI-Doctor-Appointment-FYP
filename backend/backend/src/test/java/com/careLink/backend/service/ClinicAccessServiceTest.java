package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.entity.*;
import com.careLink.backend.dto.ClinicProfileUpdateRequest;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.ClinicStaffRepository;
import com.careLink.backend.security.ClinicPrincipal;
import java.util.*;
import org.junit.jupiter.api.*;

class ClinicAccessServiceTest {
    ClinicStaffRepository repository = mock(ClinicStaffRepository.class);
    ClinicAccessService service = new ClinicAccessService(repository);
    ClinicPrincipal principal = new ClinicPrincipal("uid", "clinic@example.com");
    AppUser user = new AppUser("uid", "clinic@example.com", "Admin", "+6012");
    Clinic clinic = new Clinic("Clinic", "REG-1", "+6012", "clinic@example.com", "Address", "City", "State", "50000",
            List.of("General Practice"), "Description", "Mon-Fri", "clinics/uid/credentials/doc.pdf");

    @BeforeEach void membership() { when(repository.findByUserFirebaseUid("uid")).thenReturn(Optional.of(new ClinicStaff(user, clinic))); }

    @Test void pendingClinicIsDeniedDashboard() { assertEquals(403, assertThrows(ApiException.class, () -> service.verifiedAdminClinic(principal)).getStatus().value()); }

    @Test void verifiedClinicCanOpenDashboard() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        assertEquals("Clinic", service.verifiedAdminClinic(principal).getName());
    }

    @Test void rejectedClinicIsDeniedAndReasonIsReturned() {
        clinic.setVerificationStatus(VerificationStatus.REJECTED, "Document is unreadable");
        assertEquals("Document is unreadable", service.status(principal).rejectionReason());
        assertThrows(ApiException.class, () -> service.verifiedAdminClinic(principal));
    }

    @Test void disabledUserIsDenied() {
        user.setActive(false);
        assertEquals(403, assertThrows(ApiException.class, () -> service.profile(principal)).getStatus().value());
    }

    @Test void verifiedAdminCanEditPublicProfileWithoutChangingLegalIdentity() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        var result = service.updateProfile(principal, new ClinicProfileUpdateRequest(
                "+60377882211", "hello@clinic.my", List.of("General Practice", "Vaccination"),
                "Updated public description", "Monday: 08:00-17:00"));

        assertEquals("Clinic", result.name());
        assertEquals("REG-1", result.registrationNumber());
        assertEquals("hello@clinic.my", result.email());
        assertEquals(List.of("General Practice", "Vaccination"), result.specialities());
    }

    @Test void doctorCannotEditClinicProfile() {
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        when(repository.findByUserFirebaseUid("uid"))
                .thenReturn(Optional.of(new ClinicStaff(user, clinic, "DOCTOR")));
        var request = new ClinicProfileUpdateRequest("+60377882211", "hello@clinic.my",
                List.of("General Practice"), null, "Monday: Closed");

        assertEquals(403, assertThrows(ApiException.class, () -> service.updateProfile(principal, request))
                .getStatus().value());
    }
}
