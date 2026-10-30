package com.careLink.backend.dto;

import com.careLink.backend.entity.ClinicStaff;
import com.careLink.backend.entity.DoctorProfile;
import java.time.Instant;
import java.util.UUID;

public record DoctorResponse(UUID staffId, String fullName, String email, String phone,
                             String registrationType, String registrationNumber, String speciality,
                             String mmcVerificationStatus, String mmcRegisteredName, Integer mmcLatestApcYear,
                             String mmcSourceUrl, Instant mmcVerifiedAt, boolean active,
                             boolean mustChangePassword, String temporaryPassword) {
    public static DoctorResponse from(ClinicStaff staff, DoctorProfile profile) {
        return from(staff, profile, null);
    }

    public static DoctorResponse from(ClinicStaff staff, DoctorProfile profile, String temporaryPassword) {
        return new DoctorResponse(staff.getId(), staff.getUser().getFullName(), staff.getUser().getEmail(),
                staff.getUser().getPhone(), profile.getRegistrationType(), profile.getRegistrationNumber(),
                profile.getSpeciality(), profile.getMmcVerificationStatus(), profile.getMmcRegisteredName(),
                profile.getMmcLatestApcYear(), profile.getMmcSourceUrl(), profile.getMmcVerifiedAt(),
                staff.getUser().isActive(), staff.getUser().isMustChangePassword(), temporaryPassword);
    }
}
