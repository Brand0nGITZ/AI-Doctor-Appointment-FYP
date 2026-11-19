package com.careLink.backend.service;

import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.ClinicStaff;
import com.careLink.backend.entity.VerificationStatus;
import com.careLink.backend.repository.AppUserRepository;
import com.careLink.backend.repository.ClinicRepository;
import com.careLink.backend.repository.ClinicStaffRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Removes a rejected clinic application completely: the clinic, its administrator account, the uploaded documents
 * and the Firebase sign-in. Nothing of a rejected application is kept, so the clinic can register again, with the
 * same email, once it has corrected documents.
 */
@Service
public class ClinicApplicationDiscarder {
    private static final Logger log = LoggerFactory.getLogger(ClinicApplicationDiscarder.class);
    private final ClinicRepository clinics;
    private final ClinicStaffRepository staff;
    private final AppUserRepository users;
    private final CredentialStorageService storage;
    private final FirebaseUserProvisioner firebase;
    private final TransactionTemplate transactions;

    public ClinicApplicationDiscarder(ClinicRepository clinics, ClinicStaffRepository staff, AppUserRepository users,
                                      CredentialStorageService storage, FirebaseUserProvisioner firebase,
                                      PlatformTransactionManager transactionManager) {
        this.clinics = clinics; this.staff = staff; this.users = users; this.storage = storage; this.firebase = firebase;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    private record Removed(List<String> files, List<String> firebaseUids) {}

    /** Deletes the application if it is rejected. Returns false (and keeps it) when it is not rejected or cannot be removed. */
    public boolean discardRejected(UUID clinicId) {
        Removed removed;
        try {
            removed = transactions.execute(status -> {
                Clinic clinic = clinics.findById(clinicId).orElse(null);
                if (clinic == null || clinic.getVerificationStatus() != VerificationStatus.REJECTED) return null;
                List<ClinicStaff> members = staff.findByClinicId(clinicId);
                List<String> uids = new ArrayList<>();
                List<String> files = new ArrayList<>();
                if (clinic.getCredentialObjectPath() != null) files.add(clinic.getCredentialObjectPath());
                if (clinic.getPracticeLicenceObjectPath() != null) files.add(clinic.getPracticeLicenceObjectPath());
                for (ClinicStaff member : members) uids.add(member.getUser().getFirebaseUid());
                staff.deleteAll(members);
                staff.flush();
                users.deleteAll(members.stream().map(ClinicStaff::getUser).toList());
                clinics.delete(clinic);
                return new Removed(files, uids);
            });
        } catch (RuntimeException exception) {
            log.warn("Rejected clinic {} could not be removed: {}", clinicId, exception.getMessage());
            return false;
        }
        if (removed == null) return false;
        removed.files().forEach(storage::deleteQuietly);
        removed.firebaseUids().forEach(firebase::deleteQuietly);
        log.info("Rejected clinic application {} was removed.", clinicId);
        return true;
    }
}
