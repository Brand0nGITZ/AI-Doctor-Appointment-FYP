package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.ClinicRegistrationRequest;
import com.careLink.backend.entity.Clinic;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

class ClinicRegistrationServiceTest {
    AppUserRepository users = mock(AppUserRepository.class);
    ClinicRepository clinics = mock(ClinicRepository.class);
    ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
    CredentialStorageService storage = mock(CredentialStorageService.class);
    ClinicGeocoder geocoder = mock(ClinicGeocoder.class);
    ClinicRegistrationService service = new ClinicRegistrationService(users, clinics, staff, storage, geocoder);
    ClinicPrincipal principal = new ClinicPrincipal("firebase-1", "clinic@example.com");

    @Test void rejectsUnsupportedCredential() {
        MockMultipartFile file = new MockMultipartFile("credential", "credential.txt", "text/plain", "x".getBytes());
        assertThrows(ApiException.class, () -> service.register(principal, request(), file));
        verifyNoInteractions(storage);
    }

    @Test void rejectsOversizedCredential() {
        MockMultipartFile file = new MockMultipartFile("credential", "credential.pdf", "application/pdf", new byte[(int) ClinicRegistrationService.MAX_FILE_SIZE + 1]);
        ApiException exception = assertThrows(ApiException.class, () -> service.register(principal, request(), file));
        assertEquals(413, exception.getStatus().value());
    }

    @Test void rejectsDuplicateRegistrationNumber() {
        // The form says "MMC-123"; the check ignores the dash, so "MMC 123" or "mmc123" on record also counts.
        when(clinics.existsByCompactRegistrationNumber("mmc123")).thenReturn(true);
        MockMultipartFile file = new MockMultipartFile("credential", "credential.pdf", "application/pdf", "pdf".getBytes());
        ApiException exception = assertThrows(ApiException.class, () -> service.register(principal, request(), file));
        assertEquals(409, exception.getStatus().value());
        verifyNoInteractions(storage);
    }

    @Test void uploadsBothRequiredCredentials() {
        MockMultipartFile business = new MockMultipartFile("businessRegistration", "business.pdf", "application/pdf", "pdf".getBytes());
        MockMultipartFile licence = new MockMultipartFile("practiceLicence", "licence.pdf", "application/pdf", "pdf".getBytes());
        when(storage.upload(principal.uid(), business)).thenReturn("business/path.pdf");
        when(storage.upload(principal.uid(), licence)).thenReturn("licence/path.pdf");
        when(users.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(clinics.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(staff.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(geocoder.locate(any(), any(), any(), any())).thenReturn(Optional.empty());

        service.register(principal, request(), business, licence);

        verify(storage).upload(principal.uid(), business);
        verify(storage).upload(principal.uid(), licence);
        verify(clinics).save(argThat(clinic -> "business/path.pdf".equals(clinic.getCredentialObjectPath())
                && "licence/path.pdf".equals(clinic.getPracticeLicenceObjectPath())));
    }

    @Test void savesClinicMapPositionFromItsAddress() {
        MockMultipartFile business = new MockMultipartFile("businessRegistration", "business.pdf", "application/pdf", "pdf".getBytes());
        when(storage.upload(principal.uid(), business)).thenReturn("business/path.pdf");
        when(users.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(clinics.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(geocoder.locate("1 Jalan Example", "Kuala Lumpur", "Kuala Lumpur", "50000"))
                .thenReturn(Optional.of(new ClinicGeocoder.Coordinates(3.14, 101.69)));
        ArgumentCaptor<Clinic> saved = ArgumentCaptor.forClass(Clinic.class);

        service.register(principal, request(), business, null);

        verify(clinics).save(saved.capture());
        assertEquals(3.14, saved.getValue().getLatitude());
        assertEquals(101.69, saved.getValue().getLongitude());
    }

    private ClinicRegistrationRequest request() {
        return new ClinicRegistrationRequest("CareLink Clinic", "MMC-123", "clinic@example.com", "+60123456789",
                "1 Jalan Example", "Kuala Lumpur", "Kuala Lumpur", "50000", List.of("General Practice"),
                "Community clinic", "Monday-Friday 09:00-17:00");
    }
}
