package com.careLink.backend.controller;

import com.careLink.backend.dto.*;
import com.careLink.backend.security.ClinicPrincipal;
import com.careLink.backend.service.PatientBookingService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/patient-booking")
public class PatientBookingController {
    private final PatientBookingService service;

    public PatientBookingController(PatientBookingService service) { this.service = service; }

    @GetMapping("/clinics")
    List<PatientClinicResponse> clinics(@AuthenticationPrincipal ClinicPrincipal principal,
                                        @RequestParam(required = false) LocalDate from,
                                        @RequestParam(required = false) LocalDate to,
                                        @RequestParam(required = false) Long triageSessionId) {
        return service.clinics(principal, from, to, triageSessionId);
    }

    @GetMapping("/clinics/{clinicId}/slots")
    List<PatientSlotResponse> slots(@AuthenticationPrincipal ClinicPrincipal principal,
                                    @PathVariable UUID clinicId,
                                    @RequestParam(required = false) LocalDate from,
                                    @RequestParam(required = false) LocalDate to) {
        return service.slots(principal, clinicId, from, to);
    }

    @PostMapping("/appointments")
    ResponseEntity<PatientBookingResponse> book(@AuthenticationPrincipal ClinicPrincipal principal,
                                                 @Valid @RequestBody PatientBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.book(principal, request));
    }

    @GetMapping("/appointments")
    List<PatientBookingResponse> appointments(@AuthenticationPrincipal ClinicPrincipal principal) {
        return service.appointments(principal);
    }

    @PatchMapping("/appointments/{appointmentId}/cancel")
    PatientBookingResponse cancel(@AuthenticationPrincipal ClinicPrincipal principal,
                                  @PathVariable UUID appointmentId) {
        return service.cancel(principal, appointmentId);
    }

    @GetMapping("/appointments/{appointmentId}")
    PatientBookingResponse appointment(@AuthenticationPrincipal ClinicPrincipal principal,
                                       @PathVariable UUID appointmentId) {
        return service.appointment(principal, appointmentId);
    }
}
