package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "clinic_patients")
public class ClinicPatient {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "clinic_id") private Clinic clinic;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "patient_id") private PatientRecord patientRecord;
    @Column(name = "patient_reference", nullable = false, length = 40) private String reference;
    @Column(name = "full_name", nullable = false, length = 150) private String fullName;
    @Column(nullable = false, length = 30) private String phone;
    @Column(name = "ic_number", nullable = false, length = 14) private String icNumber;
    @Column(name = "date_of_birth") private LocalDate dateOfBirth;
    @Column(length = 20) private String gender;
    @Column(name = "emergency_contact", length = 30) private String emergencyContact;
    @Column(name = "known_allergies", columnDefinition = "text") private String knownAllergies;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected ClinicPatient() {}

    public ClinicPatient(Clinic clinic, String reference, String fullName, String phone, String icNumber,
                         LocalDate dateOfBirth, String gender, String emergencyContact, String knownAllergies) {
        this.id = UUID.randomUUID(); this.clinic = clinic; this.reference = reference; this.createdAt = Instant.now();
        update(fullName, phone, icNumber, dateOfBirth, gender, emergencyContact, knownAllergies);
        this.createdAt = this.updatedAt;
    }

    public void update(String fullName, String phone, String icNumber, LocalDate dateOfBirth, String gender,
                       String emergencyContact, String knownAllergies) {
        this.fullName = fullName.trim(); this.phone = phone.trim(); this.icNumber = icNumber.trim();
        this.dateOfBirth = dateOfBirth; this.gender = gender; this.emergencyContact = trimToNull(emergencyContact);
        this.knownAllergies = trimToNull(knownAllergies); this.updatedAt = Instant.now();
    }

    private static String trimToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    public UUID getId() { return id; }
    public void linkPatientRecord(PatientRecord patientRecord) { this.patientRecord = patientRecord; }
    public PatientRecord getPatientRecord() { return patientRecord; }
    public String getReference() { return reference; }
    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public String getIcNumber() { return icNumber; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public String getGender() { return gender; }
    public String getEmergencyContact() { return emergencyContact; }
    public String getKnownAllergies() { return knownAllergies; }
}
