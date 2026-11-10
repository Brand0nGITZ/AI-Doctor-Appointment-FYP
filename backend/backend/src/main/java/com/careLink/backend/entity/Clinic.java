package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "clinics")
public class Clinic {
    @Id private UUID id;
    @Column(nullable = false, length = 200) private String name;
    @Column(name = "registration_no", nullable = false, unique = true, length = 80) private String registrationNumber;
    @Column(nullable = false, length = 30) private String phone;
    @Column(nullable = false) private String email;
    @Column(nullable = false, columnDefinition = "text") private String address;
    @Column(nullable = false, length = 100) private String city;
    @Column(nullable = false, length = 100) private String state;
    @Column(nullable = false, length = 20) private String postcode;
    @Column(nullable = false, columnDefinition = "text") private String specialities;
    @Column(columnDefinition = "text") private String description;
    @Column(name = "operating_hours", nullable = false, columnDefinition = "text") private String operatingHours;
    /** Weekly lunch breaks in the same "Monday: 13:00-14:00; ..." format as operatingHours. Null means no breaks. */
    @Column(name = "break_hours", columnDefinition = "text") private String breakHours;
    @Column(nullable = false, length = 50) private String timezone;
    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 20) private VerificationStatus verificationStatus;
    @Column(name = "rejection_reason", columnDefinition = "text") private String rejectionReason;
    @Column(name = "credential_object_path", nullable = false, columnDefinition = "text") private String credentialObjectPath;
    @Column(name = "practice_licence_object_path", columnDefinition = "text") private String practiceLicenceObjectPath;
    @Column(name = "is_active", nullable = false) private boolean active;
    /** The clinic owner or person in charge, recorded at registration so no registry search is needed. */
    @Column(name = "owner_name", length = 150) private String ownerName;
    @Column(name = "owner_email", length = 255) private String ownerEmail;
    @Column(name = "owner_phone", length = 30) private String ownerPhone;
    /** The system's own check of the uploaded documents: RUNNING, PASSED, FAILED or UNAVAILABLE. */
    @Column(name = "auto_check_status", length = 20) private String autoCheckStatus;
    /** One finding per line, e.g. "SSM number matches the form". */
    @Column(name = "auto_check_notes", columnDefinition = "text") private String autoCheckNotes;
    /** JSON of the fields read from the SSM certificate. */
    @Column(name = "ssm_details", columnDefinition = "text") private String ssmDetails;
    @Column(name = "auto_checked_at") private Instant autoCheckedAt;
    private Double latitude;
    private Double longitude;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected Clinic() {}

    public Clinic(String name, String registrationNumber, String phone, String email, String address,
                  String city, String state, String postcode, List<String> specialities, String description,
                  String operatingHours, String credentialObjectPath) {
        this(name, registrationNumber, phone, email, address, city, state, postcode, specialities, description,
                operatingHours, credentialObjectPath, null);
    }

    public Clinic(String name, String registrationNumber, String phone, String email, String address,
                  String city, String state, String postcode, List<String> specialities, String description,
                  String operatingHours, String credentialObjectPath, String practiceLicenceObjectPath) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.registrationNumber = registrationNumber;
        this.phone = phone;
        this.email = email;
        this.address = address;
        this.city = city;
        this.state = state;
        this.postcode = postcode;
        this.specialities = String.join(",", specialities);
        this.description = description;
        this.operatingHours = operatingHours;
        this.credentialObjectPath = credentialObjectPath;
        this.practiceLicenceObjectPath = practiceLicenceObjectPath;
        this.timezone = "Asia/Kuala_Lumpur";
        this.verificationStatus = VerificationStatus.PENDING;
        this.active = true;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getRegistrationNumber() { return registrationNumber; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public String getAddress() { return address; }
    public String getCity() { return city; }
    public String getState() { return state; }
    public String getPostcode() { return postcode; }
    public List<String> getSpecialities() { return specialities == null || specialities.isBlank() ? List.of() : Arrays.asList(specialities.split(",")); }
    public String getDescription() { return description; }
    public String getOperatingHours() { return operatingHours; }
    public String getBreakHours() { return breakHours; }
    public void updateBreakHours(String breakHours) {
        this.breakHours = breakHours == null || breakHours.isBlank() ? null : breakHours.trim();
        this.updatedAt = Instant.now();
    }
    public String getCredentialObjectPath() { return credentialObjectPath; }
    public String getPracticeLicenceObjectPath() { return practiceLicenceObjectPath; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public String getRejectionReason() { return rejectionReason; }
    public boolean isActive() { return active; }
    public String getTimezone() { return timezone; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Double getLatitude() { return latitude; }
    public Double getLongitude() { return longitude; }
    public void setLocation(double latitude, double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }
    public void updateProfile(String phone, String email, List<String> specialities, String description,
                              String operatingHours) {
        this.phone = phone.trim();
        this.email = email.trim().toLowerCase();
        this.specialities = String.join(",", specialities.stream().map(String::trim).toList());
        this.description = description == null || description.isBlank() ? null : description.trim();
        this.operatingHours = operatingHours.trim();
        this.updatedAt = Instant.now();
    }
    public String getOwnerName() { return ownerName; }
    public String getOwnerEmail() { return ownerEmail; }
    public String getOwnerPhone() { return ownerPhone; }
    public String getAutoCheckStatus() { return autoCheckStatus; }
    public String getAutoCheckNotes() { return autoCheckNotes; }
    public String getSsmDetails() { return ssmDetails; }
    public Instant getAutoCheckedAt() { return autoCheckedAt; }

    public void recordOwner(String name, String email, String phone) {
        this.ownerName = blankToNull(name);
        this.ownerEmail = email == null || email.isBlank() ? null : email.trim().toLowerCase();
        this.ownerPhone = blankToNull(phone);
        this.updatedAt = Instant.now();
    }

    public void correctRegistrationNumber(String registrationNumber) {
        this.registrationNumber = registrationNumber;
        this.updatedAt = Instant.now();
    }

    public void startAutomaticCheck() {
        this.autoCheckStatus = "RUNNING";
        this.updatedAt = Instant.now();
    }

    public void recordAutomaticCheck(String status, String notes, String ssmDetails) {
        this.autoCheckStatus = status;
        this.autoCheckNotes = notes;
        this.ssmDetails = ssmDetails;
        this.autoCheckedAt = Instant.now();
        this.updatedAt = this.autoCheckedAt;
    }

    /** New documents from a clinic asked for more information; either may be kept as it was. */
    public void replaceCredentials(String credentialObjectPath, String practiceLicenceObjectPath) {
        if (credentialObjectPath != null) this.credentialObjectPath = credentialObjectPath;
        if (practiceLicenceObjectPath != null) this.practiceLicenceObjectPath = practiceLicenceObjectPath;
        this.verificationStatus = VerificationStatus.PENDING;
        this.rejectionReason = null;
        this.updatedAt = Instant.now();
    }

    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    public void setVerificationStatus(VerificationStatus status, String rejectionReason) {
        this.verificationStatus = status;
        this.rejectionReason = rejectionReason;
        this.updatedAt = Instant.now();
    }
}
