package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** A patient's phone registered for Firebase Cloud Messaging. */
@Entity
@Table(name = "patient_devices")
public class PatientDevice {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private PatientRecord patient;
    @Column(name = "fcm_token", nullable = false, unique = true, length = 512) private String fcmToken;
    @Column(nullable = false, length = 20) private String platform;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected PatientDevice() {}

    public PatientDevice(PatientRecord patient, String fcmToken, String platform) {
        this.id = UUID.randomUUID();
        this.fcmToken = fcmToken;
        this.createdAt = Instant.now();
        assignTo(patient, platform);
    }

    /** A token moves to whichever patient last signed in on that phone. */
    public void assignTo(PatientRecord patient, String platform) {
        this.patient = patient;
        this.platform = platform;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public PatientRecord getPatient() { return patient; }
    public String getFcmToken() { return fcmToken; }
    public String getPlatform() { return platform; }
}
