package com.careLink.backend.service;

import com.careLink.backend.dto.AdminClinicApplicationResponse;
import com.careLink.backend.dto.AdminIdentityResponse;
import com.careLink.backend.dto.ClinicVerificationDecisionRequest;
import com.careLink.backend.entity.AppUser;
import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.VerificationStatus;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.AppUserRepository;
import com.careLink.backend.repository.ClinicRepository;
import com.careLink.backend.repository.ClinicStaffRepository;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminClinicReviewService {
    private final AppUserRepository users;
    private final ClinicStaffRepository clinicStaff;
    private final ClinicRepository clinics;
    private final CredentialStorageService storage;
    private final RegistrationEmailService emails;

    @org.springframework.beans.factory.annotation.Autowired
    public AdminClinicReviewService(AppUserRepository users, ClinicStaffRepository clinicStaff,
                                    ClinicRepository clinics, CredentialStorageService storage, RegistrationEmailService emails) {
        this.users = users;
        this.clinicStaff = clinicStaff;
        this.clinics = clinics;
        this.storage = storage;
        this.emails = emails;
    }

    public AdminClinicReviewService(AppUserRepository users, ClinicStaffRepository clinicStaff,
                                    ClinicRepository clinics, CredentialStorageService storage) {
        this(users, clinicStaff, clinics, storage, null);
    }

    @Transactional(readOnly = true)
    public AdminIdentityResponse identity(String firebaseUid) {
        return AdminIdentityResponse.from(requireAdministrator(firebaseUid));
    }

    @Transactional(readOnly = true)
    public List<AdminClinicApplicationResponse> list(String firebaseUid, String status) {
        requireAdministrator(firebaseUid);
        if (status == null || status.isBlank())
            return clinics.findAllByOrderByCreatedAtDesc().stream().map(AdminClinicApplicationResponse::from).toList();
        VerificationStatus requested = parseStatus(status);
        return clinics.findByVerificationStatusOrderByCreatedAtDesc(requested).stream()
                .map(AdminClinicApplicationResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AdminClinicApplicationResponse detail(String firebaseUid, UUID clinicId) {
        requireAdministrator(firebaseUid);
        return AdminClinicApplicationResponse.from(findClinic(clinicId));
    }

    @Transactional(readOnly = true)
    public CredentialFile credential(String firebaseUid, UUID clinicId, String type) {
        requireAdministrator(firebaseUid);
        Clinic clinic = findClinic(clinicId);
        String objectPath = "PRACTICE_LICENCE".equalsIgnoreCase(type)
                ? clinic.getPracticeLicenceObjectPath()
                : clinic.getCredentialObjectPath();
        return storage.download(objectPath);
    }

    @Transactional
    public AdminClinicApplicationResponse decide(String firebaseUid, UUID clinicId,
                                                  ClinicVerificationDecisionRequest request) {
        requireAdministrator(firebaseUid);
        VerificationStatus decision = parseDecision(request.decision());
        String reason = request.rejectionReason() == null ? null : request.rejectionReason().trim();
        if (decision != VerificationStatus.VERIFIED && (reason == null || reason.isBlank()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "A reason is required for this decision.");
        Clinic clinic = clinics.findByIdForReview(clinicId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Clinic application was not found."));
        clinic.setVerificationStatus(decision, decision == VerificationStatus.VERIFIED ? null : reason);
        if (emails != null) {
            // Email once the decision is saved, so the clinic is never told about a decision that was rolled back.
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override public void afterCommit() { emails.sendStatus(clinic); }
                    });
        }
        return AdminClinicApplicationResponse.from(clinic);
    }

    private AppUser requireAdministrator(String firebaseUid) {
        AppUser user = users.findByFirebaseUid(firebaseUid)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Administrator access is required."));
        if (!user.isActive() || !"ADMINISTRATOR".equals(user.getRole())
                || clinicStaff.findByUserFirebaseUid(firebaseUid).isPresent())
            throw new ApiException(HttpStatus.FORBIDDEN, "Administrator access is required.");
        return user;
    }

    private Clinic findClinic(UUID clinicId) {
        return clinics.findById(clinicId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Clinic application was not found."));
    }

    private VerificationStatus parseStatus(String value) {
        try {
            return VerificationStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Status must be PENDING, ADDITIONAL_INFO, VERIFIED, or REJECTED.");
        }
    }

    private VerificationStatus parseDecision(String value) {
        VerificationStatus status = parseStatus(value);
        if (status == VerificationStatus.PENDING)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Decision must be ADDITIONAL_INFO, VERIFIED, or REJECTED.");
        return status;
    }
}
