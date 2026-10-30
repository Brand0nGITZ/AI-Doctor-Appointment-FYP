package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "app_users")
public class AppUser {
    @Id private UUID id;
    @Column(name = "firebase_uid", nullable = false, unique = true, length = 128) private String firebaseUid;
    @Column(nullable = false, unique = true) private String email;
    @Column(name = "full_name", nullable = false, length = 150) private String fullName;
    @Column(length = 30) private String phone;
    @Column(nullable = false, length = 40) private String role;
    @Column(name = "is_active", nullable = false) private boolean active;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    @Column(name = "must_change_password", nullable = false) private boolean mustChangePassword;
    @Column(name = "password_changed_at") private Instant passwordChangedAt;

    protected AppUser() {}

    public AppUser(String firebaseUid, String email, String fullName, String phone) {
        this.id = UUID.randomUUID();
        this.firebaseUid = firebaseUid;
        this.email = email;
        this.fullName = fullName;
        this.phone = phone;
        this.role = "CLINIC_STAFF";
        this.active = true;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
        this.mustChangePassword = false;
    }

    public UUID getId() { return id; }
    public String getFirebaseUid() { return firebaseUid; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public String getRole() { return role; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public boolean isMustChangePassword() { return mustChangePassword; }
    public void requirePasswordChange() { this.mustChangePassword = true; this.updatedAt = Instant.now(); }
    public void completePasswordChange() { this.mustChangePassword = false; this.passwordChangedAt = Instant.now(); this.updatedAt = this.passwordChangedAt; }
}
