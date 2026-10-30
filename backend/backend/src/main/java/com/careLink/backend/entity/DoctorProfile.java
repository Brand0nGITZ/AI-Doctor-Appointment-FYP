package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "doctor_profiles")
public class DoctorProfile {
    @Id private UUID id;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", unique = true) private AppUser user;
    @Column(name = "registration_number", nullable = false, length = 100) private String registrationNumber;
    @Column(name = "registration_type", nullable = false, length = 20) private String registrationType;
    @Column(nullable = false, length = 150) private String speciality;
    @Column(name = "mmc_verification_status", nullable = false, length = 30) private String mmcVerificationStatus;
    @Column(name = "mmc_registered_name", length = 150) private String mmcRegisteredName;
    @Column(name = "mmc_qualification", length = 255) private String mmcQualification;
    @Column(name = "mmc_graduated_from", length = 255) private String mmcGraduatedFrom;
    @Column(name = "mmc_latest_apc_year") private Integer mmcLatestApcYear;
    @Column(name = "mmc_principal_place_of_practice", length = 500) private String mmcPrincipalPlaceOfPractice;
    @Column(name = "mmc_source_url", length = 500) private String mmcSourceUrl;
    @Column(name = "mmc_verified_at") private Instant mmcVerifiedAt;
    @Column(name = "temporary_password_encrypted", columnDefinition = "text") private String temporaryPasswordEncrypted;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected DoctorProfile() {}

    public DoctorProfile(AppUser user, String registrationNumber, String speciality) {
        this(user, "FULL", registrationNumber, speciality);
        this.mmcVerificationStatus = "LEGACY_UNVERIFIED";
    }

    public DoctorProfile(AppUser user, String registrationType, String registrationNumber, String speciality) {
        this.id = UUID.randomUUID();
        this.user = user;
        this.registrationType = registrationType.trim();
        this.registrationNumber = registrationNumber.trim();
        this.speciality = speciality.trim();
        this.mmcVerificationStatus = "LEGACY_UNVERIFIED";
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID getId() { return id; }
    public AppUser getUser() { return user; }
    public String getRegistrationType() { return registrationType; }
    public String getRegistrationNumber() { return registrationNumber; }
    public String getSpeciality() { return speciality; }
    public String getMmcVerificationStatus() { return mmcVerificationStatus; }
    public String getMmcRegisteredName() { return mmcRegisteredName; }
    public String getMmcQualification() { return mmcQualification; }
    public String getMmcGraduatedFrom() { return mmcGraduatedFrom; }
    public Integer getMmcLatestApcYear() { return mmcLatestApcYear; }
    public String getMmcPrincipalPlaceOfPractice() { return mmcPrincipalPlaceOfPractice; }
    public String getMmcSourceUrl() { return mmcSourceUrl; }
    public Instant getMmcVerifiedAt() { return mmcVerifiedAt; }
    public String getTemporaryPasswordEncrypted() { return temporaryPasswordEncrypted; }
    public void recordMmcVerification(String registeredName, String qualification, String graduatedFrom,
                                      Integer latestApcYear, String principalPlaceOfPractice,
                                      String sourceUrl, Instant verifiedAt) {
        this.mmcVerificationStatus = "VERIFIED";
        this.mmcRegisteredName = registeredName;
        this.mmcQualification = qualification;
        this.mmcGraduatedFrom = graduatedFrom;
        this.mmcLatestApcYear = latestApcYear;
        this.mmcPrincipalPlaceOfPractice = principalPlaceOfPractice;
        this.mmcSourceUrl = sourceUrl;
        this.mmcVerifiedAt = verifiedAt;
        this.updatedAt = Instant.now();
    }
    public void storeTemporaryPassword(String encrypted) { this.temporaryPasswordEncrypted = encrypted; this.updatedAt = Instant.now(); }
    public void clearTemporaryPassword() { this.temporaryPasswordEncrypted = null; this.updatedAt = Instant.now(); }
}
