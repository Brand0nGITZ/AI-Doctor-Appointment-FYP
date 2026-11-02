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
    @Column(nullable = false, length = 50) private String timezone;
    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 20) private VerificationStatus verificationStatus;
    @Column(name = "rejection_reason", columnDefinition = "text") private String rejectionReason;
    @Column(name = "credential_object_path", nullable = false, columnDefinition = "text") private String credentialObjectPath;
    @Column(name = "practice_licence_object_path", columnDefinition = "text") private String practiceLicenceObjectPath;
    @Column(name = "is_active", nullable = false) private boolean active;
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
    public String getCredentialObjectPath() { return credentialObjectPath; }
    public String getPracticeLicenceObjectPath() { return practiceLicenceObjectPath; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public String getRejectionReason() { return rejectionReason; }
    public boolean isActive() { return active; }
    public String getTimezone() { return timezone; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void updateProfile(String phone, String email, List<String> specialities, String description,
                              String operatingHours) {
        this.phone = phone.trim();
        this.email = email.trim().toLowerCase();
        this.specialities = String.join(",", specialities.stream().map(String::trim).toList());
        this.description = description == null || description.isBlank() ? null : description.trim();
        this.operatingHours = operatingHours.trim();
        this.updatedAt = Instant.now();
    }
    public void setVerificationStatus(VerificationStatus status, String rejectionReason) {
        this.verificationStatus = status;
        this.rejectionReason = rejectionReason;
        this.updatedAt = Instant.now();
    }
}
