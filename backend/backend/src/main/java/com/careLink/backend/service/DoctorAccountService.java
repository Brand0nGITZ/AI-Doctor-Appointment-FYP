package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.*;
import com.careLink.backend.security.ClinicPrincipal;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DoctorAccountService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final String SYMBOLS = "!@#$%";
    private final ClinicAccessService access;
    private final AppUserRepository users;
    private final ClinicStaffRepository staff;
    private final DoctorProfileRepository profiles;
    private final FirebaseUserProvisioner firebase;
    private final TemporaryPasswordCipher passwordCipher;
    private final MmcVerificationService mmcVerification;

    public DoctorAccountService(ClinicAccessService access, AppUserRepository users, ClinicStaffRepository staff,
                                DoctorProfileRepository profiles, FirebaseUserProvisioner firebase,
                                TemporaryPasswordCipher passwordCipher, MmcVerificationService mmcVerification) {
        this.access = access; this.users = users; this.staff = staff; this.profiles = profiles; this.firebase = firebase;
        this.passwordCipher = passwordCipher;
        this.mmcVerification = mmcVerification;
    }

    @Transactional(readOnly = true)
    public List<DoctorResponse> list(ClinicPrincipal principal) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        return staff.findByClinicIdAndStaffRoleOrderByUserFullNameAsc(clinic.getId(), "DOCTOR").stream()
                .map(member -> {
                    DoctorProfile profile = profiles.findByUserId(member.getUser().getId())
                            .orElseThrow(() -> new IllegalStateException("Doctor profile is missing."));
                    String temporaryPassword = member.getUser().isMustChangePassword()
                            ? viewableTemporaryPassword(profile) : null;
                    return DoctorResponse.from(member, profile, temporaryPassword);
                })
                .toList();
    }

    @Transactional
    public DoctorResponse create(ClinicPrincipal principal, DoctorCreateRequest request) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String fullName = request.fullName().trim().toUpperCase(Locale.ROOT);
        String registration = request.registrationNumber().trim();
        if (users.existsByEmailIgnoreCase(email))
            throw new ApiException(HttpStatus.CONFLICT, "An account already exists for this email address.");
        if (profiles.existsByRegistrationNumberIgnoreCase(registration))
            throw new ApiException(HttpStatus.CONFLICT, "This doctor registration number is already in use.");
        MmcVerificationResponse verification = mmcVerification.verify(new MmcVerificationRequest(
                fullName, request.registrationType(), registration));
        requireVerified(verification);
        boolean doctorAlreadyRegistered = profiles.findByMmcVerificationStatus("VERIFIED").stream()
                .anyMatch(existing -> sameVerifiedDoctor(existing, verification));
        if (doctorAlreadyRegistered)
            throw new ApiException(HttpStatus.CONFLICT,
                    "This doctor is already registered under a CareLink clinic. A doctor account can belong to only one clinic.");
        String password = temporaryPassword();
        String uid = null;
        try {
            uid = firebase.create(email, password, fullName);
            AppUser user = new AppUser(uid, email, fullName, clean(request.phone()));
            user.requirePasswordChange();
            users.save(user);
            ClinicStaff membership = staff.save(new ClinicStaff(user, clinic, "DOCTOR"));
            DoctorProfile profile = new DoctorProfile(user, request.registrationType(), registration, request.speciality());
            profile.recordMmcVerification(verification.registeredName(), verification.qualification(),
                    verification.graduatedFrom(), verification.latestApcYear(), verification.principalPlaceOfPractice(),
                    verification.sourceUrl(), verification.checkedAt());
            profile = profiles.save(profile);
            profile.storeTemporaryPassword(passwordCipher.encrypt(password));
            profiles.flush();
            return DoctorResponse.from(membership, profile, password);
        } catch (ApiException exception) {
            firebase.deleteQuietly(uid);
            throw exception;
        } catch (Exception exception) {
            firebase.deleteQuietly(uid);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The doctor account could not be created in Firebase. Check the Firebase service account and try again.");
        }
    }

    @Transactional(readOnly = true)
    public MmcVerificationResponse verifyMmc(ClinicPrincipal principal, MmcVerificationRequest request) {
        access.verifiedAdminClinic(principal);
        return mmcVerification.verify(request);
    }

    @Transactional
    public void completePasswordChange(ClinicPrincipal principal) {
        ClinicStaff membership = access.verifiedDoctorMembership(principal, false);
        membership.getUser().completePasswordChange();
        profiles.findByUserId(membership.getUser().getId()).ifPresent(DoctorProfile::clearTemporaryPassword);
    }

    @Transactional
    public DoctorResponse resetTemporaryPassword(ClinicPrincipal principal, UUID staffId) {
        Clinic clinic = access.verifiedAdminClinic(principal);
        ClinicStaff membership = staff.findByIdAndClinicIdAndStaffRole(staffId, clinic.getId(), "DOCTOR")
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Doctor account was not found."));
        DoctorProfile profile = profiles.findByUserId(membership.getUser().getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Doctor profile was not found."));
        if (!membership.getUser().isMustChangePassword())
            throw new ApiException(HttpStatus.CONFLICT,
                    "This doctor has already created a private password. Only pending accounts can receive a new temporary password.");
        String password = temporaryPassword();
        try {
            firebase.updatePassword(membership.getUser().getFirebaseUid(), password);
            membership.getUser().requirePasswordChange();
            profile.storeTemporaryPassword(passwordCipher.encrypt(password));
            profiles.flush();
            return DoctorResponse.from(membership, profile, password);
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The temporary password could not be reset in Firebase.");
        }
    }

    private static String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private static String normalizedDoctorIdentity(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^\\p{L}\\p{N}]", "")
                .toUpperCase(Locale.ROOT);
    }

    private static boolean sameVerifiedDoctor(DoctorProfile existing, MmcVerificationResponse candidate) {
        String existingName = normalizedDoctorIdentity(existing.getMmcRegisteredName());
        String candidateName = normalizedDoctorIdentity(candidate.registeredName());
        if (existingName.isEmpty() || !existingName.equals(candidateName)) return false;

        String existingQualification = normalizedDoctorIdentity(existing.getMmcQualification());
        String candidateQualification = normalizedDoctorIdentity(candidate.qualification());
        String existingInstitution = normalizedDoctorIdentity(existing.getMmcGraduatedFrom());
        String candidateInstitution = normalizedDoctorIdentity(candidate.graduatedFrom());
        return !existingQualification.isEmpty()
                && !existingInstitution.isEmpty()
                && existingQualification.equals(candidateQualification)
                && existingInstitution.equals(candidateInstitution);
    }

    private static void requireVerified(MmcVerificationResponse verification) {
        if (verification.verified()) return;
        if ("UNAVAILABLE".equals(verification.status()))
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, verification.message());
        throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, verification.message());
    }

    private String viewableTemporaryPassword(DoctorProfile profile) {
        try {
            return passwordCipher.decrypt(profile.getTemporaryPasswordEncrypted());
        } catch (ApiException exception) {
            return null;
        }
    }

    private static String temporaryPassword() {
        List<Character> chars = new ArrayList<>();
        chars.add(pick(UPPER)); chars.add(pick(LOWER)); chars.add(pick(DIGITS)); chars.add(pick(SYMBOLS));
        String all = UPPER + LOWER + DIGITS + SYMBOLS;
        while (chars.size() < 16) chars.add(pick(all));
        Collections.shuffle(chars, RANDOM);
        StringBuilder result = new StringBuilder();
        chars.forEach(result::append);
        return result.toString();
    }

    private static char pick(String source) { return source.charAt(RANDOM.nextInt(source.length())); }
}
