package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ClinicRegistrationService {
    static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    static final Set<String> ALLOWED_TYPES = Set.of(MediaType.APPLICATION_PDF_VALUE, MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE);
    private final AppUserRepository users;
    private final ClinicRepository clinics;
    private final ClinicStaffRepository staff;
    private final CredentialStorageService storage;
    private final ClinicVerificationService verification;
    private final OcrProcessor ocr;
    private final ClinicGeocoder geocoder;
    private final ClinicApplicationDiscarder discarder;

    @Autowired
    public ClinicRegistrationService(AppUserRepository users, ClinicRepository clinics, ClinicStaffRepository staff,
                                     CredentialStorageService storage, ClinicVerificationService verification, OcrProcessor ocr,
                                     ClinicGeocoder geocoder, ClinicApplicationDiscarder discarder) {
        this.users = users; this.clinics = clinics; this.staff = staff; this.storage = storage;
        this.verification = verification; this.ocr = ocr; this.geocoder = geocoder; this.discarder = discarder;
    }

    public ClinicRegistrationService(AppUserRepository users, ClinicRepository clinics, ClinicStaffRepository staff,
                                     CredentialStorageService storage, ClinicGeocoder geocoder) {
        this(users, clinics, staff, storage, null, null, geocoder, null);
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
        String lunchProblem = ClinicHours.breakProblem(request.operatingHours(), request.breakHours());
        if (lunchProblem != null) throw new ApiException(HttpStatus.BAD_REQUEST, lunchProblem);
        String registrationNumber = request.registrationNumber().trim().toUpperCase(Locale.ROOT);
        if (clinics.existsByCompactRegistrationNumber(SsmDocumentReader.compact(registrationNumber)))
            throw new ApiException(HttpStatus.CONFLICT, "This clinic registration number is already registered.");

        String objectPath = storage.upload(principal.uid(), businessRegistration);
        String practiceLicencePath = null;
        try {
            if (practiceLicence != null) practiceLicencePath = storage.upload(principal.uid(), practiceLicence);
            AppUser user = users.save(new AppUser(principal.uid(), principal.email().toLowerCase(Locale.ROOT), request.clinicName().trim() + " Administrator", request.phoneNumber().trim()));
            Clinic clinic = new Clinic(request.clinicName().trim(), registrationNumber, request.phoneNumber().trim(),
                    principal.email().toLowerCase(Locale.ROOT), request.address().trim(), request.city().trim(), request.state().trim(),
                    request.postcode().trim(), request.specialities().stream().map(String::trim).toList(),
                    request.description() == null ? null : request.description().trim(), request.operatingHours().trim(),
                    objectPath, practiceLicencePath);
            clinic.recordOwner(request.ownerName(), request.ownerEmail(), request.ownerPhone());
            clinic.updateBreakHours(request.breakHours());
            Clinic unsaved = clinic;
            geocoder.locate(unsaved.getAddress(), unsaved.getCity(), unsaved.getState(), unsaved.getPostcode())
                    .ifPresent(found -> unsaved.setLocation(found.latitude(), found.longitude()));
            clinic = clinics.save(clinic);
            staff.save(new ClinicStaff(user, clinic));
            verifyAfterCommit(clinic.getId());
            return ClinicProfileResponse.from(clinic);
        } catch (RuntimeException exception) {
            storage.deleteQuietly(objectPath);
            storage.deleteQuietly(practiceLicencePath);
            throw exception;
        }
    }

    /**
     * Replaces the documents of an application that was asked for more information, optionally correcting the SSM
     * number, then checks the application again.
     */
    @Transactional
    public ClinicProfileResponse resubmit(ClinicPrincipal principal, String registrationNumber,
                                          MultipartFile businessRegistration, MultipartFile practiceLicence) {
        ClinicStaff membership = staff.findByUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No clinic registration exists for this account."));
        if (!"ADMIN".equals(membership.getStaffRole()))
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the clinic administrator can update the registration.");
        Clinic clinic = membership.getClinic();
        if (clinic.getVerificationStatus() != VerificationStatus.ADDITIONAL_INFO)
            throw new ApiException(HttpStatus.CONFLICT, "Documents can only be updated when CareLink has asked for more information.");
        boolean hasBusiness = businessRegistration != null && !businessRegistration.isEmpty();
        boolean hasLicence = practiceLicence != null && !practiceLicence.isEmpty();
        String number = registrationNumber == null ? "" : registrationNumber.trim().toUpperCase(Locale.ROOT);
        boolean newNumber = !number.isEmpty()
                && !SsmDocumentReader.compact(number).equals(SsmDocumentReader.compact(clinic.getRegistrationNumber()));
        if (!hasBusiness && !hasLicence && !newNumber)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Upload at least one corrected document, or correct the SSM number.");
        if (hasBusiness) validateCredential(businessRegistration, "Business registration certificate");
        if (hasLicence) validateCredential(practiceLicence, "Medical practice licence");
        if (newNumber && clinics.existsOtherByCompactRegistrationNumber(SsmDocumentReader.compact(number), clinic.getId()))
            throw new ApiException(HttpStatus.CONFLICT, "This clinic registration number is already registered.");

        String oldBusiness = clinic.getCredentialObjectPath(), oldLicence = clinic.getPracticeLicenceObjectPath();
        String businessPath = hasBusiness ? storage.upload(principal.uid(), businessRegistration) : null;
        String licencePath = null;
        try {
            if (hasLicence) licencePath = storage.upload(principal.uid(), practiceLicence);
        } catch (RuntimeException exception) {
            storage.deleteQuietly(businessPath);
            throw exception;
        }
        if (newNumber) clinic.correctRegistrationNumber(number);
        clinic.replaceCredentials(businessPath, licencePath);
        String replacedBusiness = hasBusiness ? oldBusiness : null, replacedLicence = hasLicence ? oldLicence : null;
        afterCommit(() -> {
            storage.deleteQuietly(replacedBusiness);
            storage.deleteQuietly(replacedLicence);
        });
        verifyAfterCommit(clinic.getId());
        return ClinicProfileResponse.from(membership);
    }

    /**
     * Removes the signed-in clinic's rejected application completely, so it can register again. The automatic check
     * already does this when it rejects; this covers an application rejected before that.
     */
    public void discardRejected(ClinicPrincipal principal) {
        ClinicStaff membership = staff.findByUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No clinic registration exists for this account."));
        if (membership.getClinic().getVerificationStatus() != VerificationStatus.REJECTED)
            throw new ApiException(HttpStatus.CONFLICT, "Only a rejected application can be removed.");
        if (discarder == null || !discarder.discardRejected(membership.getClinic().getId()))
            throw new ApiException(HttpStatus.CONFLICT, "The application could not be removed. Please try again.");
    }

    /** Reads an SSM document so the registration form can be filled in from it. Nothing is stored. */
    public SsmExtractionResponse readSsm(MultipartFile file) {
        validateCredential(file, "SSM document");
        if (ocr == null) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Document reading is not available.");
        try {
            String text = ocr.extract(file.getOriginalFilename() == null ? "ssm" : file.getOriginalFilename(),
                    file.getContentType(), file.getBytes()).text();
            return SsmExtractionResponse.from(SsmDocumentReader.read(text));
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The SSM document could not be read.");
        } catch (RuntimeException exception) {
            if (exception instanceof ApiException api) throw api;
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The document reader is busy or offline. Fill in the details yourself, or try again in a minute.");
        }
    }

    private void verifyAfterCommit(UUID clinicId) {
        if (verification != null) afterCommit(() -> verification.verifyInBackground(clinicId));
    }

    private static void afterCommit(Runnable task) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) { task.run(); return; }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { task.run(); }
        });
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
