package com.careLink.backend.controller;

import com.careLink.backend.dto.*;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class DoctorController {
    private final DoctorAccountService accounts;
    private final DoctorDashboardService dashboard;

    public DoctorController(DoctorAccountService accounts, DoctorDashboardService dashboard) {
        this.accounts = accounts; this.dashboard = dashboard;
    }

    @GetMapping("/api/clinic/doctors")
    List<DoctorResponse> doctors(@AuthenticationPrincipal ClinicPrincipal principal) { return accounts.list(principal); }

    @PostMapping("/api/clinic/doctors")
    ResponseEntity<DoctorResponse> create(@AuthenticationPrincipal ClinicPrincipal principal,
                                          @Valid @RequestBody DoctorCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(accounts.create(principal, request));
    }

    @PostMapping("/api/clinic/doctors/mmc-verification")
    MmcVerificationResponse verifyMmc(@AuthenticationPrincipal ClinicPrincipal principal,
                                      @Valid @RequestBody MmcVerificationRequest request) {
        return accounts.verifyMmc(principal, request);
    }

    @PostMapping("/api/clinic/doctors/{staffId}/temporary-password/reset")
    DoctorResponse resetTemporaryPassword(@AuthenticationPrincipal ClinicPrincipal principal,
                                          @PathVariable java.util.UUID staffId) {
        return accounts.resetTemporaryPassword(principal, staffId);
    }

    @PostMapping("/api/account/complete-password-change")
    ResponseEntity<Void> passwordChanged(@AuthenticationPrincipal ClinicPrincipal principal) {
        accounts.completePasswordChange(principal);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/doctor-dashboard/summary")
    DoctorDashboardResponse doctorDashboard(@AuthenticationPrincipal ClinicPrincipal principal,
                                            @RequestParam(required = false) LocalDate date) {
        return dashboard.dashboard(principal, date);
    }

    @PostMapping("/api/doctor-dashboard/appointments/{appointmentId}/start")
    DoctorDashboardResponse startConsultation(@AuthenticationPrincipal ClinicPrincipal principal,
                                              @PathVariable java.util.UUID appointmentId) {
        return dashboard.start(principal, appointmentId);
    }
}
