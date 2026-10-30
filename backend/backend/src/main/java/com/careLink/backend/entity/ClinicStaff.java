package com.careLink.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "clinic_staff")
public class ClinicStaff {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", unique = true) private AppUser user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "clinic_id") private Clinic clinic;
    @Column(name = "staff_role", nullable = false, length = 30) private String staffRole;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    protected ClinicStaff() {}

    public ClinicStaff(AppUser user, Clinic clinic) {
        this(user, clinic, "ADMIN");
    }

    public ClinicStaff(AppUser user, Clinic clinic, String staffRole) {
        this.id = UUID.randomUUID();
        this.user = user;
        this.clinic = clinic;
        this.staffRole = staffRole;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public AppUser getUser() { return user; }
    public Clinic getClinic() { return clinic; }
    public String getStaffRole() { return staffRole; }
}
