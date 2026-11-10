package com.careLink.backend.dto;

import com.careLink.backend.entity.Clinic;
import com.careLink.backend.entity.ClinicStaff;
import java.util.List;
import java.util.UUID;

public record ClinicProfileResponse(UUID clinicId, String name, String registrationNumber, String email,
                                    String phone, String address, String city, String state, String postcode,
                                    List<String> specialities, String description, String operatingHours,
                                    String breakHours, String verificationStatus, String rejectionReason, UUID staffId,
                                    String staffRole, boolean mustChangePassword,
                                    String accountName, String accountEmail, int slotsRemoved) {
    public static ClinicProfileResponse from(Clinic clinic) {
        return new ClinicProfileResponse(clinic.getId(), clinic.getName(), clinic.getRegistrationNumber(),
                clinic.getEmail(), clinic.getPhone(), clinic.getAddress(), clinic.getCity(), clinic.getState(),
                clinic.getPostcode(), clinic.getSpecialities(), clinic.getDescription(), clinic.getOperatingHours(),
                clinic.getBreakHours(), clinic.getVerificationStatus().name(), clinic.getRejectionReason(), null, "ADMIN", false,
                clinic.getName(), clinic.getEmail(), 0);
    }

    public static ClinicProfileResponse from(ClinicStaff membership) {
        Clinic clinic = membership.getClinic();
        return new ClinicProfileResponse(clinic.getId(), clinic.getName(), clinic.getRegistrationNumber(),
                clinic.getEmail(), clinic.getPhone(), clinic.getAddress(), clinic.getCity(), clinic.getState(),
                clinic.getPostcode(), clinic.getSpecialities(), clinic.getDescription(), clinic.getOperatingHours(),
                clinic.getBreakHours(), clinic.getVerificationStatus().name(), clinic.getRejectionReason(), membership.getId(),
                membership.getStaffRole(), membership.getUser().isMustChangePassword(),
                membership.getUser().getFullName(), membership.getUser().getEmail(), 0);
    }

    /** The same profile, noting how many unbooked slots were removed because they no longer fit the new hours. */
    public ClinicProfileResponse withSlotsRemoved(int removed) {
        return new ClinicProfileResponse(clinicId, name, registrationNumber, email, phone, address, city, state, postcode,
                specialities, description, operatingHours, breakHours, verificationStatus, rejectionReason, staffId,
                staffRole, mustChangePassword, accountName, accountEmail, removed);
    }
}
