package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "patients")
public class PatientRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "patient_id")
    private Long id;
    @Column(name = "ic_number", nullable = false, unique = true) private String icNumber;
    @Column(name = "date_of_birth") private LocalDate dateOfBirth;
    private String gender;
    @Column(name = "emergency_contact") private String emergencyContact;
    @Column(name = "known_allergies") private String knownAllergies;
    @Column(name = "account_status", nullable = false) private String accountStatus;
    @Column(name = "appointment_reminders_enabled", nullable = false) private boolean appointmentRemindersEnabled = true;
    @Column(name = "medication_reminders_enabled", nullable = false) private boolean medicationRemindersEnabled = true;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "app_user_id")
    private AppUser appUser;

    protected PatientRecord() {}

    public PatientRecord(String icNumber, LocalDate dateOfBirth, String gender,
                         String emergencyContact, String knownAllergies) {
        this.icNumber = icNumber.trim();
        this.accountStatus = "ACTIVE";
        this.createdAt = Instant.now();
        update(dateOfBirth, gender, emergencyContact, knownAllergies);
        this.createdAt = this.updatedAt;
    }

    public void update(LocalDate dateOfBirth, String gender, String emergencyContact, String knownAllergies) {
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.emergencyContact = trimToNull(emergencyContact);
        this.knownAllergies = trimToNull(knownAllergies);
        this.updatedAt = Instant.now();
    }

    private static String trimToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    public Long getId() { return id; }
    public String getIcNumber() { return icNumber; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public String getGender() { return gender; }
    public String getEmergencyContact() { return emergencyContact; }
    public String getKnownAllergies() { return knownAllergies; }
    public String getAccountStatus() { return accountStatus; }
    public AppUser getAppUser() { return appUser; }
    public boolean isMedicationRemindersEnabled() { return medicationRemindersEnabled; }
    public void setMedicationRemindersEnabled(boolean enabled) { this.medicationRemindersEnabled = enabled; }
    public boolean isAppointmentRemindersEnabled() { return appointmentRemindersEnabled; }
    public void setAppointmentRemindersEnabled(boolean enabled) {
        this.appointmentRemindersEnabled = enabled;
        this.updatedAt = Instant.now();
    }
}
