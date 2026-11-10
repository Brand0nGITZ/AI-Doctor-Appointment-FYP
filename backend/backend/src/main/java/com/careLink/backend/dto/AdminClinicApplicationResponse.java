package com.careLink.backend.dto;

import com.careLink.backend.entity.Clinic;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AdminClinicApplicationResponse(UUID clinicId, String name, String registrationNumber,
        String email, String phone, String address, String city, String state, String postcode,
        List<String> specialities, String description, String operatingHours, String verificationStatus,
        String rejectionReason, boolean credentialAvailable, boolean practiceLicenceAvailable,
        Instant submittedAt, Instant updatedAt, String ownerName, String ownerEmail, String ownerPhone,
        String autoCheckStatus, List<String> autoCheckNotes, String ssmDetails, Instant autoCheckedAt) {
    public static AdminClinicApplicationResponse from(Clinic clinic) {
        return new AdminClinicApplicationResponse(clinic.getId(), clinic.getName(), clinic.getRegistrationNumber(),
                clinic.getEmail(), clinic.getPhone(), clinic.getAddress(), clinic.getCity(), clinic.getState(),
                clinic.getPostcode(), clinic.getSpecialities(), clinic.getDescription(), clinic.getOperatingHours(),
                clinic.getVerificationStatus().name(), clinic.getRejectionReason(),
                clinic.getCredentialObjectPath() != null && !clinic.getCredentialObjectPath().isBlank(),
                clinic.getPracticeLicenceObjectPath() != null && !clinic.getPracticeLicenceObjectPath().isBlank(),
                clinic.getCreatedAt(), clinic.getUpdatedAt(), clinic.getOwnerName(), clinic.getOwnerEmail(),
                clinic.getOwnerPhone(), clinic.getAutoCheckStatus(),
                clinic.getAutoCheckNotes() == null ? List.of() : clinic.getAutoCheckNotes().lines().filter(line -> !line.isBlank()).toList(),
                clinic.getSsmDetails(), clinic.getAutoCheckedAt());
    }
}
