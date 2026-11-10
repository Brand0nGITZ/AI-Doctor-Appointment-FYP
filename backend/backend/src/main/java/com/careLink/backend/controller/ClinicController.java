package com.careLink.backend.controller;

import com.careLink.backend.dto.*;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.ClinicAccessService;
import com.careLink.backend.service.ClinicScheduleService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class ClinicController {
    private final ClinicAccessService service;
    private final ClinicScheduleService schedule;
    public ClinicController(ClinicAccessService service, ClinicScheduleService schedule) {
        this.service = service;
        this.schedule = schedule;
    }

    @GetMapping("/api/clinics/me")
    ClinicProfileResponse me(@AuthenticationPrincipal ClinicPrincipal principal) { return service.profile(principal); }

    @PatchMapping("/api/clinics/me")
    ClinicProfileResponse update(@AuthenticationPrincipal ClinicPrincipal principal,
                                 @Valid @RequestBody ClinicProfileUpdateRequest request) {
        return schedule.updateProfile(principal, request);
    }

    @GetMapping("/api/clinics/application-status")
    ApplicationStatusResponse status(@AuthenticationPrincipal ClinicPrincipal principal) { return service.status(principal); }

    @GetMapping("/api/clinic-dashboard/summary")
    DashboardSummaryResponse dashboard(@AuthenticationPrincipal ClinicPrincipal principal) { return service.dashboard(principal); }
}
