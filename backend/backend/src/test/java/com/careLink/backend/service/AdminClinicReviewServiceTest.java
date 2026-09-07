package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.ClinicVerificationDecisionRequest;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AdminClinicReviewServiceTest {
    AppUserRepository users = mock(AppUserRepository.class);
    ClinicStaffRepository clinicStaff = mock(ClinicStaffRepository.class);
    ClinicRepository clinics = mock(ClinicRepository.class);
    CredentialStorageService storage = mock(CredentialStorageService.class);
    AdminClinicReviewService service = new AdminClinicReviewService(users, clinicStaff, clinics, storage);
    AppUser administrator = mock(AppUser.class);

    @BeforeEach
    void administratorAccess() {
        when(users.findByFirebaseUid("admin-uid")).thenReturn(Optional.of(administrator));
        when(administrator.isActive()).thenReturn(true);
        when(administrator.getRole()).thenReturn("ADMINISTRATOR");
        when(clinicStaff.findByUserFirebaseUid("admin-uid")).thenReturn(Optional.empty());
    }

    @Test
    void listsPendingApplicationsForAdministrator() {
        Clinic clinic = clinic();
        when(clinics.findByVerificationStatusOrderByCreatedAtDesc(VerificationStatus.PENDING))
                .thenReturn(List.of(clinic));

        var result = service.list("admin-uid", "pending");

        assertEquals(1, result.size());
        assertEquals("PENDING", result.getFirst().verificationStatus());
    }

    @Test
    void returnsAdministratorIdentity() {
        when(administrator.getFullName()).thenReturn("CareLink Administrator");
        when(administrator.getEmail()).thenReturn("admin@carelink.test");

        var result = service.identity("admin-uid");

        assertEquals("CareLink Administrator", result.name());
        assertEquals("ADMINISTRATOR", result.role());
    }

    @Test
    void approvesApplicationAndClearsRejectionReason() {
        Clinic clinic = clinic();
        when(clinics.findByIdForReview(clinic.getId())).thenReturn(Optional.of(clinic));

        var result = service.decide("admin-uid", clinic.getId(),
                new ClinicVerificationDecisionRequest("VERIFIED", null));

        assertEquals("VERIFIED", result.verificationStatus());
        assertNull(result.rejectionReason());
    }

    @Test
    void rejectionRequiresReason() {
        ApiException exception = assertThrows(ApiException.class, () -> service.decide("admin-uid", UUID.randomUUID(),
                new ClinicVerificationDecisionRequest("REJECTED", " ")));

        assertEquals(400, exception.getStatus().value());
        verify(clinics, never()).findByIdForReview(any());
    }

    @Test
    void informationRequestStoresReason() {
        Clinic clinic = clinic();
        when(clinics.findByIdForReview(clinic.getId())).thenReturn(Optional.of(clinic));

        var result = service.decide("admin-uid", clinic.getId(),
                new ClinicVerificationDecisionRequest("ADDITIONAL_INFO", "Upload a clearer licence."));

        assertEquals("ADDITIONAL_INFO", result.verificationStatus());
        assertEquals("Upload a clearer licence.", result.rejectionReason());
    }

    @Test
    void clinicStaffCannotReviewApplicationsEvenWithAdminRole() {
        when(clinicStaff.findByUserFirebaseUid("admin-uid")).thenReturn(Optional.of(mock(ClinicStaff.class)));

        ApiException exception = assertThrows(ApiException.class, () -> service.list("admin-uid", null));

        assertEquals(403, exception.getStatus().value());
    }

    private Clinic clinic() {
        return new Clinic("Pending Clinic", "REG-" + UUID.randomUUID(), "+6012", "clinic@example.com",
                "Address", "Kuala Lumpur", "Kuala Lumpur", "50000", List.of("General Practice"),
                "Description", "Mon-Fri", "clinics/uid/credentials/file.pdf");
    }
}
