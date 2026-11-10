package com.careLink.backend.controller;

import com.careLink.backend.dto.*;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.AppointmentService;
import com.careLink.backend.service.ClinicAccessService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {
    private final AppointmentService service;
    private final ClinicAccessService access;
    public AppointmentController(AppointmentService service, ClinicAccessService access) { this.service = service; this.access = access; }

    @GetMapping
    List<AppointmentResponse> list(@AuthenticationPrincipal ClinicPrincipal principal,
                                   @RequestParam LocalDate from, @RequestParam LocalDate to) {
        access.verifiedAdminClinic(principal); return service.list(principal, from, to);
    }

    @GetMapping("/walk-in-options")
    WalkInOptionsResponse options(@AuthenticationPrincipal ClinicPrincipal principal,
                                  @RequestParam LocalDate date, @RequestParam LocalTime arrivalTime) {
        access.verifiedAdminClinic(principal); return service.options(principal, date, arrivalTime);
    }

    @PostMapping("/walk-ins")
    ResponseEntity<AppointmentResponse> register(@AuthenticationPrincipal ClinicPrincipal principal,
                                                  @Valid @RequestBody WalkInRequest request) {
        access.verifiedAdminClinic(principal); return ResponseEntity.status(HttpStatus.CREATED).body(service.registerWalkIn(principal, request));
    }

    @PatchMapping("/{appointmentId}/approve")
    AppointmentResponse approve(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable java.util.UUID appointmentId) {
        access.verifiedAdminClinic(principal); return service.approve(principal, appointmentId);
    }

    @PatchMapping("/{appointmentId}/reject")
    AppointmentResponse reject(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable java.util.UUID appointmentId,
                               @Valid @RequestBody AppointmentDecisionRequest request) {
        access.verifiedAdminClinic(principal); return service.reject(principal, appointmentId, request.reason());
    }

    @PatchMapping("/{appointmentId}/cancel")
    AppointmentResponse cancel(@AuthenticationPrincipal ClinicPrincipal principal, @PathVariable java.util.UUID appointmentId,
                               @Valid @RequestBody ClinicCancellationRequest request) {
        access.verifiedAdminClinic(principal); return service.cancelByClinic(principal, appointmentId, request.category(), request.reason());
    }
}
