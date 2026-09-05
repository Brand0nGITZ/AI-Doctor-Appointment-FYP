package com.careLink.backend.dto;

import com.careLink.backend.entity.Clinic;
import java.util.List;
import java.util.UUID;

public record ClinicProfileResponse(UUID clinicId, String name, String registrationNumber, String email,
                                    String phone, String address, String city, String state, String postcode,
                                    List<String> specialities, String description, String operatingHours,
                                    String verificationStatus, String rejectionReason) {
    public static ClinicProfileResponse from(Clinic clinic) {
        return new ClinicProfileResponse(clinic.getId(), clinic.getName(), clinic.getRegistrationNumber(),
                clinic.getEmail(), clinic.getPhone(), clinic.getAddress(), clinic.getCity(), clinic.getState(),
                clinic.getPostcode(), clinic.getSpecialities(), clinic.getDescription(), clinic.getOperatingHours(),
                clinic.getVerificationStatus().name(), clinic.getRejectionReason());
    }
}
