package com.careLink.backend.controller;

import com.careLink.backend.dto.AnalyticsDashboardResponse;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.AnalyticsService;
import com.careLink.backend.service.ClinicAccessService;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AnalyticsController {
    private final AnalyticsService service;
    private final ClinicAccessService access;
    public AnalyticsController(AnalyticsService service, ClinicAccessService access) { this.service = service; this.access = access; }

    @GetMapping("/api/analytics")
    AnalyticsDashboardResponse dashboard(
            @AuthenticationPrincipal ClinicPrincipal principal,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        access.verifiedAdminClinic(principal); return service.dashboard(principal, from, to);
    }
}
