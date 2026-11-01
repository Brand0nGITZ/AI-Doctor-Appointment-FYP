package com.careLink.backend.service;

import com.careLink.backend.dto.*;
import com.careLink.backend.entity.*;
import com.careLink.backend.exception.ApiException;
import com.careLink.backend.repository.ClinicStaffRepository;
import com.careLink.backend.security.ClinicPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClinicAccessService {
    private final ClinicStaffRepository staff;
    public ClinicAccessService(ClinicStaffRepository staff) { this.staff = staff; }

    @Transactional(readOnly = true)
    public ClinicProfileResponse profile(ClinicPrincipal principal) { return ClinicProfileResponse.from(membership(principal)); }

    @Transactional(readOnly = true)
    public ApplicationStatusResponse status(ClinicPrincipal principal) {
        Clinic clinic = membership(principal).getClinic();
        return new ApplicationStatusResponse(clinic.getVerificationStatus().name(), clinic.getRejectionReason());
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse dashboard(ClinicPrincipal principal) {
        Clinic clinic = verifiedAdminClinic(principal);
        return new DashboardSummaryResponse(clinic.getId(), clinic.getName(), "Your verified clinic dashboard is ready.");
    }

    @Transactional
    public ClinicProfileResponse updateProfile(ClinicPrincipal principal, ClinicProfileUpdateRequest request) {
        Clinic clinic = verifiedAdminMembership(principal).getClinic();
        clinic.updateProfile(request.phone(), request.email(), request.specialities(), request.description(),
                request.operatingHours());
        return ClinicProfileResponse.from(clinic);
    }

    @Transactional(readOnly = true)
    public Clinic verifiedClinic(ClinicPrincipal principal) {
        Clinic clinic = membership(principal).getClinic();
        if (clinic.getVerificationStatus() != VerificationStatus.VERIFIED)
            throw new ApiException(HttpStatus.FORBIDDEN, "Clinic verification is required before dashboard access.");
        return clinic;
    }

    @Transactional(readOnly = true)
    public Clinic verifiedAdminClinic(ClinicPrincipal principal) {
        return verifiedAdminMembership(principal).getClinic();
    }

    @Transactional(readOnly = true)
    public ClinicStaff verifiedAdminMembership(ClinicPrincipal principal) {
        ClinicStaff membership = verifiedMembership(principal);
        if (!"ADMIN".equals(membership.getStaffRole()))
            throw new ApiException(HttpStatus.FORBIDDEN, "Clinic administrator access is required.");
        return membership;
    }

    @Transactional(readOnly = true)
    public ClinicStaff verifiedDoctorMembership(ClinicPrincipal principal, boolean requirePasswordChanged) {
        ClinicStaff membership = verifiedMembership(principal);
        if (!"DOCTOR".equals(membership.getStaffRole()))
            throw new ApiException(HttpStatus.FORBIDDEN, "Doctor access is required.");
        if (requirePasswordChanged && membership.getUser().isMustChangePassword())
            throw new ApiException(HttpStatus.FORBIDDEN, "Change your temporary password before continuing.");
        return membership;
    }

    private ClinicStaff verifiedMembership(ClinicPrincipal principal) {
        ClinicStaff membership = membership(principal);
        if (membership.getClinic().getVerificationStatus() != VerificationStatus.VERIFIED)
            throw new ApiException(HttpStatus.FORBIDDEN, "Clinic verification is required before dashboard access.");
        return membership;
    }

    private ClinicStaff membership(ClinicPrincipal principal) {
        ClinicStaff membership = staff.findByUserFirebaseUid(principal.uid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No clinic registration exists for this account."));
        if (!membership.getUser().isActive() || !membership.getClinic().isActive())
            throw new ApiException(HttpStatus.FORBIDDEN, "This clinic account is disabled.");
        return membership;
    }
}
