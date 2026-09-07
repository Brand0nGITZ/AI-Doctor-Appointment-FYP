package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ClinicRegistrationService {
    static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    static final Set<String> ALLOWED_TYPES = Set.of(MediaType.APPLICATION_PDF_VALUE, MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE);
    private final AppUserRepository users;
    private final ClinicRepository clinics;
    private final ClinicStaffRepository staff;
    private final CredentialStorageService storage;

    public ClinicRegistrationService(AppUserRepository users, ClinicRepository clinics, ClinicStaffRepository staff, CredentialStorageService storage) {
        this.users = users; this.clinics = clinics; this.staff = staff; this.storage = storage;
    }

    @Transactional
    public ClinicProfileResponse register(ClinicPrincipal principal, ClinicRegistrationRequest request, MultipartFile credential) {
        return register(principal, request, credential, null);
    }

    @Transactional
    public ClinicProfileResponse register(ClinicPrincipal principal, ClinicRegistrationRequest request,
                                          MultipartFile businessRegistration, MultipartFile practiceLicence) {
        validateCredential(businessRegistration, "Business registration certificate");
        if (practiceLicence != null) validateCredential(practiceLicence, "Medical practice licence");
        if (!principal.email().equalsIgnoreCase(request.clinicEmail()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Clinic email must match the authenticated Firebase account.");
        if (users.existsByFirebaseUid(principal.uid()))
            throw new ApiException(HttpStatus.CONFLICT, "This Firebase account already has a clinic registration. Log in to view its status.");
        String registrationNumber = request.registrationNumber().trim().toUpperCase(Locale.ROOT);
        if (clinics.existsByRegistrationNumberIgnoreCase(registrationNumber))
            throw new ApiException(HttpStatus.CONFLICT, "This clinic registration number is already registered.");

        String objectPath = storage.upload(principal.uid(), businessRegistration);
        String practiceLicencePath = null;
        try {
            if (practiceLicence != null) practiceLicencePath = storage.upload(principal.uid(), practiceLicence);
            AppUser user = users.save(new AppUser(principal.uid(), principal.email().toLowerCase(Locale.ROOT), request.clinicName().trim() + " Administrator", request.phoneNumber().trim()));
            Clinic clinic = clinics.save(new Clinic(request.clinicName().trim(), registrationNumber, request.phoneNumber().trim(),
                    principal.email().toLowerCase(Locale.ROOT), request.address().trim(), request.city().trim(), request.state().trim(),
                    request.postcode().trim(), request.specialities().stream().map(String::trim).toList(),
                    request.description() == null ? null : request.description().trim(), request.operatingHours().trim(),
                    objectPath, practiceLicencePath));
            staff.save(new ClinicStaff(user, clinic));
            return ClinicProfileResponse.from(clinic);
        } catch (RuntimeException exception) {
            storage.deleteQuietly(objectPath);
            storage.deleteQuietly(practiceLicencePath);
            throw exception;
        }
    }

    static void validateCredential(MultipartFile file) {
        validateCredential(file, "Credential document");
    }

    static void validateCredential(MultipartFile file, String label) {
        if (file == null || file.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, label + " is required.");
        if (file.getSize() > MAX_FILE_SIZE) throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, label + " must not exceed 10 MB.");
        if (!ALLOWED_TYPES.contains(file.getContentType())) throw new ApiException(HttpStatus.BAD_REQUEST, label + " must be a PDF, JPEG, or PNG file.");
    }
}
