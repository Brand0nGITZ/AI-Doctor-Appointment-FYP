package com.careLink.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.careLink.backend.dto.DoctorCreateRequest;
import com.careLink.backend.dto.DoctorResponse;
import com.careLink.backend.dto.MmcVerificationResponse;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DoctorAccountServiceTest {
    private final ClinicAccessService access = mock(ClinicAccessService.class);
    private final AppUserRepository users = mock(AppUserRepository.class);
    private final ClinicStaffRepository staff = mock(ClinicStaffRepository.class);
    private final DoctorProfileRepository profiles = mock(DoctorProfileRepository.class);
    private final FirebaseUserProvisioner firebase = mock(FirebaseUserProvisioner.class);
    private final TemporaryPasswordCipher cipher = mock(TemporaryPasswordCipher.class);
    private final MmcVerificationService mmc = mock(MmcVerificationService.class);
    private final DoctorAccountService service = new DoctorAccountService(access, users, staff, profiles, firebase, cipher, mmc);
    private final ClinicPrincipal principal = new ClinicPrincipal("admin-uid", "admin@clinic.test");
    private final Clinic clinic = verifiedClinic();

    @Test
    void createsSeparateFirebaseDoctorWithOneTimeTemporaryPassword() throws Exception {
        when(access.verifiedAdminClinic(principal)).thenReturn(clinic);
        when(firebase.create(eq("doctor@clinic.test"), anyString(), eq("DR. MAYA TAN"))).thenReturn("doctor-uid");
        when(users.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(staff.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(profiles.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(cipher.encrypt(anyString())).thenReturn("encrypted-password");
        when(mmc.verify(any())).thenReturn(verified("Dr. Maya Tan", "MMC-123"));

        DoctorResponse created = service.create(principal,
                new DoctorCreateRequest("Dr. Maya Tan", "Doctor@Clinic.test", "+60123456789", "FULL", "MMC-123", "Family Medicine"));

        assertEquals("doctor@clinic.test", created.email());
        assertTrue(created.mustChangePassword());
        assertNotNull(created.temporaryPassword());
        assertTrue(created.temporaryPassword().length() >= 16);
        verify(firebase).create(eq("doctor@clinic.test"), eq(created.temporaryPassword()), eq("DR. MAYA TAN"));
        assertEquals("DR. MAYA TAN", created.fullName());
        verify(profiles).flush();
        assertEquals("VERIFIED", created.mmcVerificationStatus());
    }

    @Test
    void completingSetupClearsTheDashboardPasswordGate() {
        AppUser doctorUser = new AppUser("doctor-uid", "doctor@clinic.test", "Dr. Maya Tan", null);
        doctorUser.requirePasswordChange();
        ClinicStaff doctor = new ClinicStaff(doctorUser, clinic, "DOCTOR");
        DoctorProfile profile = new DoctorProfile(doctorUser, "MMC-123", "Family Medicine");
        profile.storeTemporaryPassword("encrypted-password");
        when(access.verifiedDoctorMembership(principal, false)).thenReturn(doctor);
        when(profiles.findByUserId(doctorUser.getId())).thenReturn(Optional.of(profile));

        service.completePasswordChange(principal);

        assertFalse(doctorUser.isMustChangePassword());
        assertNull(profile.getTemporaryPasswordEncrypted());
    }

    @Test
    void adminCanResetAndRecoverALostTemporaryPassword() throws Exception {
        AppUser doctorUser = new AppUser("doctor-uid", "doctor@clinic.test", "Dr. Maya Tan", null);
        doctorUser.requirePasswordChange();
        ClinicStaff doctor = new ClinicStaff(doctorUser, clinic, "DOCTOR");
        DoctorProfile profile = new DoctorProfile(doctorUser, "MMC-123", "Family Medicine");
        when(access.verifiedAdminClinic(principal)).thenReturn(clinic);
        when(staff.findByIdAndClinicIdAndStaffRole(doctor.getId(), clinic.getId(), "DOCTOR"))
                .thenReturn(Optional.of(doctor));
        when(profiles.findByUserId(doctorUser.getId())).thenReturn(Optional.of(profile));
        when(cipher.encrypt(anyString())).thenReturn("encrypted-new-password");

        DoctorResponse reset = service.resetTemporaryPassword(principal, doctor.getId());

        assertTrue(reset.mustChangePassword());
        assertNotNull(reset.temporaryPassword());
        verify(firebase).updatePassword("doctor-uid", reset.temporaryPassword());
        assertEquals("encrypted-new-password", profile.getTemporaryPasswordEncrypted());
    }

    @Test
    void adminCannotResetDoctorWhoAlreadyCreatedAPrivatePassword() {
        AppUser doctorUser = new AppUser("doctor-uid", "doctor@clinic.test", "Dr. Maya Tan", null);
        ClinicStaff doctor = new ClinicStaff(doctorUser, clinic, "DOCTOR");
        DoctorProfile profile = new DoctorProfile(doctorUser, "MMC-123", "Family Medicine");
        when(access.verifiedAdminClinic(principal)).thenReturn(clinic);
        when(staff.findByIdAndClinicIdAndStaffRole(doctor.getId(), clinic.getId(), "DOCTOR"))
                .thenReturn(Optional.of(doctor));
        when(profiles.findByUserId(doctorUser.getId())).thenReturn(Optional.of(profile));

        ApiException error = assertThrows(ApiException.class,
                () -> service.resetTemporaryPassword(principal, doctor.getId()));

        assertEquals(409, error.getStatus().value());
        verifyNoInteractions(firebase);
    }

    @Test
    void doesNotCreateFirebaseAccountWhenMmcNameDoesNotMatch() {
        when(access.verifiedAdminClinic(principal)).thenReturn(clinic);
        when(mmc.verify(any())).thenReturn(new MmcVerificationResponse("NAME_MISMATCH", false, "FULL", "123",
                "DR OFFICIAL NAME", null, null, null, null, "https://merits.mmc.gov.my", java.time.Instant.now(),
                "The registration number exists, but the name does not match the MMC record."));

        ApiException error = assertThrows(ApiException.class, () -> service.create(principal,
                new DoctorCreateRequest("Different Name", "doctor@clinic.test", null, "FULL", "123", "General")));

        assertEquals(422, error.getStatus().value());
        verifyNoInteractions(firebase);
    }

    @Test
    void rejectsSameVerifiedDoctorUsingAnotherRegistrationTypeAndNumber() {
        when(access.verifiedAdminClinic(principal)).thenReturn(clinic);
        when(mmc.verify(any())).thenReturn(verified("Dr. Maya Tan", "FULL-456"));
        AppUser existingUser = new AppUser("existing-uid", "existing@clinic.test", "Dr Maya Tan", null);
        DoctorProfile existingProfile = new DoctorProfile(existingUser, "PROVISIONAL", "PROV-123", "Family Medicine");
        existingProfile.recordMmcVerification("DR MAYA TAN", "MBBS", "University", 2026,
                "Clinic", "https://merits.mmc.gov.my/viewDoctor/1/search", java.time.Instant.now());
        when(profiles.findByMmcVerificationStatus("VERIFIED")).thenReturn(List.of(existingProfile));

        ApiException error = assertThrows(ApiException.class, () -> service.create(principal,
                new DoctorCreateRequest("Dr Maya Tan", "other@clinic.test", null,
                        "FULL", "FULL-456", "Family Medicine")));

        assertEquals(409, error.getStatus().value());
        assertEquals("This doctor is already registered under a CareLink clinic. A doctor account can belong to only one clinic.",
                error.getMessage());
        verifyNoInteractions(firebase);
    }

    @Test
    void allowsDifferentDoctorsWhoShareTheSameMmcName() throws Exception {
        when(access.verifiedAdminClinic(principal)).thenReturn(clinic);
        when(firebase.create(eq("namesake@clinic.test"), anyString(), eq("DR MAYA TAN"))).thenReturn("namesake-uid");
        when(users.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(staff.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(profiles.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(cipher.encrypt(anyString())).thenReturn("encrypted-password");
        when(mmc.verify(any())).thenReturn(new MmcVerificationResponse("VERIFIED", true, "FULL", "FULL-999",
                "Dr Maya Tan", "MD", "Different University", 2026, "Other Clinic",
                "https://merits.mmc.gov.my/viewDoctor/2/search", java.time.Instant.now(), "MMC identity verified."));

        AppUser existingUser = new AppUser("existing-uid", "existing@clinic.test", "Dr Maya Tan", null);
        DoctorProfile namesake = new DoctorProfile(existingUser, "FULL", "FULL-111", "General Practice");
        namesake.recordMmcVerification("Dr Maya Tan", "MBBS", "University", 2026,
                "Clinic", "https://merits.mmc.gov.my/viewDoctor/1/search", java.time.Instant.now());
        when(profiles.findByMmcVerificationStatus("VERIFIED")).thenReturn(List.of(namesake));

        DoctorResponse created = service.create(principal,
                new DoctorCreateRequest("Dr Maya Tan", "namesake@clinic.test", null,
                        "FULL", "FULL-999", "General Practice"));

        assertEquals("namesake@clinic.test", created.email());
        verify(firebase).create(eq("namesake@clinic.test"), anyString(), eq("DR MAYA TAN"));
    }

    private static MmcVerificationResponse verified(String name, String registration) {
        return new MmcVerificationResponse("VERIFIED", true, "FULL", registration, name, "MBBS", "University",
                2026, "Clinic", "https://merits.mmc.gov.my/viewDoctor/1/search", java.time.Instant.now(),
                "MMC identity verified.");
    }

    private static Clinic verifiedClinic() {
        Clinic clinic = new Clinic("Clinic", "REG-DOC", "+6012", "clinic@test", "Address", "City", "State", "50000",
                List.of("General Practice"), null, "Mon-Fri", "credentials.pdf");
        clinic.setVerificationStatus(VerificationStatus.VERIFIED, null);
        return clinic;
    }
}
